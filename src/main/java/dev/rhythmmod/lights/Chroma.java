package dev.rhythmmod.lights;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Razer keyboards, through the Chroma service that comes with Razer Synapse. */
public final class Chroma implements Board {
    private final String at;
    private long beat;

    public Chroma(int port) throws IOException {
        JsonObject o = new JsonObject(), who = new JsonObject();
        o.addProperty("title", "Encore Edition"); o.addProperty("description", "A rhythm game in Minecraft");
        who.addProperty("name", "Encore Edition"); who.addProperty("contact", "https://github.com/MyloTheMaker/Rhythm-Mod");
        o.add("author", who);
        JsonArray d = new JsonArray(); d.add("keyboard");
        o.add("device_supported", d); o.addProperty("category", "game");
        JsonObject a = call("POST", "http://localhost:" + port + "/razer/chromasdk", o);
        String uri = a.has("uri") ? a.get("uri").getAsString() : "";
        if (!uri.matches("http://(localhost|127\\.0\\.0\\.1):\\d+(/[\\w/]*)?")) throw new IOException("Razer Chroma said no");
        at = uri;
        beat = System.nanoTime();
    }
    @Override public String name() { return "Razer keyboard"; }
    private static JsonObject call(String how, String url, JsonObject o) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection(java.net.Proxy.NO_PROXY);
        c.setRequestMethod(how);
        c.setConnectTimeout(400);
        c.setReadTimeout(2500);
        c.setInstanceFollowRedirects(false);
        if (o != null) { c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json"); try (var out = c.getOutputStream()) { out.write(o.toString().getBytes(StandardCharsets.UTF_8)); } }
        try (var in = c.getInputStream()) { String s = new String(in.readNBytes(1 << 16), StandardCharsets.UTF_8); return s.isBlank() ? new JsonObject() : JsonParser.parseString(s).getAsJsonObject(); } catch (RuntimeException e) { throw new IOException("a strange answer"); }
    }
    @Override public void show(Map<Integer, Integer> keys) throws IOException {
        int[][] g = new int[6][22];
        for (Map.Entry<Integer, Integer> e : keys.entrySet()) { int[] p = PLACES.get(e.getKey()); int c = e.getValue(); if (p != null) g[p[0]][p[1]] = (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255; }
        JsonArray rows = new JsonArray();
        for (int[] r : g) { JsonArray l = new JsonArray(); for (int c : r) l.add(c); rows.add(l); }
        JsonObject o = new JsonObject();
        o.addProperty("effect", "CHROMA_CUSTOM");
        o.add("param", rows);
        JsonObject a = call("PUT", at + "/keyboard", o);
        if (a.has("result") && a.get("result").getAsInt() != 0) throw new IOException("Razer Chroma error " + a.get("result"));
        long now = System.nanoTime();
        if (now - beat > 2_000_000_000L) { beat = now; call("PUT", at + "/heartbeat", null); }
    }
    @Override public void close() { try { call("DELETE", at, null); } catch (IOException e) { /* it lets go by itself after a while */ } }
}
