package dev.rhythmmod.client.experimental;

import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.client.Config;
import dev.rhythmmod.client.Performers;
import dev.rhythmmod.client.Session;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Shows the song on a Magic Display LED hat. Java can't use Bluetooth by itself, but Chrome and Edge can: the mod serves a small page on this
 * computer only, and the page passes the pictures on to the hat. Nothing runs unless the setting is on.
 */
public final class HatLink {
    private static volatile ServerSocket server;
    private static volatile int width = 36, height = 5, viewers;
    private static volatile String picture = "";
    private static volatile boolean hat;
    private static long made;

    static String url() { return "http://localhost:" + Config.now.hatPort + "/"; }
    static boolean linked() { return viewers > 0 && hat; }
    static String status() { return linked() ? "Hat connected" : viewers > 0 ? "Page open. Press Connect on it." : server != null ? "Press Connect the hat, then Connect on the page that opens" : "Starting..."; }

    public static synchronized void set(boolean on) {
        if (!on) { ServerSocket s = server; server = null; if (s != null) try { s.close(); } catch (IOException ignored) {} return; }
        if (server != null) return;
        try {
            ServerSocket s = new ServerSocket(Config.now.hatPort, 8, InetAddress.getLoopbackAddress());
            server = s;
            thread(() -> { while (server == s) try { Socket c = s.accept(); thread(() -> serve(c, s)); } catch (IOException e) { if (server == s) RhythmMod.LOG.warn("Hat link: {}", e.toString()); return; } });
        } catch (IOException e) { RhythmMod.LOG.warn("The hat link can't use port {}: {}", Config.now.hatPort, e.toString()); }
    }
    private static void thread(Runnable r) { Thread t = new Thread(r, "Rhythm Mod hat"); t.setDaemon(true); t.start(); }

    private static void serve(Socket c, ServerSocket s) {
        try (c) {
            c.setSoTimeout(5000);
            c.setTcpNoDelay(true);
            BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.US_ASCII));
            String[] ask = String.valueOf(in.readLine()).split(" ");
            String host = "", site = "";
            int lines = 0;
            for (String l; (l = in.readLine()) != null && !l.isEmpty() && lines++ < 100; ) { String low = l.toLowerCase(); if (low.startsWith("host:")) host = low.substring(5).trim(); if (low.startsWith("sec-fetch-site:")) site = low.substring(15).trim(); }
            OutputStream out = c.getOutputStream();
            // only our own page may listen in, not some website that points at this computer
            if (ask.length < 2 || !ask[0].equals("GET") || !host.equals("localhost:" + s.getLocalPort()) && !host.equals("127.0.0.1:" + s.getLocalPort()) || site.equals("cross-site") && ask[1].startsWith("/events")) { out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII)); return; }
            if (ask[1].startsWith("/events")) { events(out, ask[1], s); return; }
            byte[] page;
            try (InputStream f = HatLink.class.getResourceAsStream("/assets/rhythmmod/hat.html")) { page = ask[1].equals("/") ? f.readAllBytes() : new byte[0]; }
            out.write(("HTTP/1.1 " + (page.length > 0 ? "200 OK" : "404 Not Found") + "\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nX-Frame-Options: DENY\r\nContent-Length: " + page.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.write(page);
        } catch (IOException ignored) {}
    }

    private static int number(String q, String key, int d, int lo, int hi) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("[?&]" + key + "=(\\d{1,4})").matcher(q); return m.find() ? Math.max(lo, Math.min(hi, Integer.parseInt(m.group(1)))) : d; }

    /** Every new picture, as it's made. */
    private static void events(OutputStream out, String q, ServerSocket s) throws IOException {
        width = number(q, "w", 36, 8, 128);
        height = number(q, "h", 5, 5, 32);
        boolean on = number(q, "hat", 0, 0, 1) == 1;
        out.write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        synchronized (HatLink.class) { viewers++; }
        if (on) hat = true;
        try {
            String last = null;
            long sent = 0;
            while (server == s) {
                String p = picture;
                long now = System.currentTimeMillis();
                if (!p.equals(last) || now - sent > 2000) { out.write(("data: " + p + "\n\n").getBytes(StandardCharsets.US_ASCII)); out.flush(); last = p; sent = now; }
                Thread.sleep(15);
            }
        } catch (InterruptedException ignored) {} finally { synchronized (HatLink.class) { viewers--; } if (on) hat = false; }
    }

    // ---------------------------------------------------------------- the pictures

    /** Every frame; makes at most 30 pictures a second, and none when nobody's looking. */
    public static void draw() {
        if (viewers == 0) return;
        long now = System.nanoTime();
        if (now - made < 33_000_000) return;
        made = now;
        int w = width, h = height;
        boolean[][] f = new boolean[w][h];
        Session.Player me = Session.me != null ? Session.me : Session.players.values().stream().findFirst().orElse(null);
        if (me == null || Session.song == null) word(f, "READY", w, h);
        else if (Session.over) word(f, me.run.grade(), w, h);
        else if (Session.on && Session.time() < 0) { int n = (int) Math.ceil(-Session.time() / (750 * Session.rate)); word(f, n <= 3 ? String.valueOf(Math.max(1, n)) : "GO", w, h); }
        else switch (Config.now.hatLook) {
            case "eq" -> bars(f, w, h, now);
            case "combo" -> word(f, now - me.missedAt < 500_000_000L && me.missedAt != 0 ? "X" : String.valueOf(me.combo), w, h);
            case "face" -> face(f, w, h, me, now);
            case "score" -> score(f, w, h, me);
            default -> lanes(f, w, h, me, now);
        }
        StringBuilder s = new StringBuilder(w * 8);
        for (int x = 0; x < w; x++) { long v = 0; for (int y = 0; y < 32; y++) v = v << 1 | (y < h && f[x][y] ? 1 : 0); s.append(String.format("%08x", v)); }
        picture = s.toString();
    }

    private static boolean lit(Session.Player p, int l, long now) { return p.lit[l] != 0 && now - p.lit[l] < 170_000_000L || p.run.held(l); }
    private static void fill(boolean[][] f, int x0, int y0, int x1, int y1) { for (int x = Math.max(0, x0); x < Math.min(f.length, x1); x++) for (int y = Math.max(0, y0); y < Math.min(f[0].length, y1); y++) f[x][y] = true; }

    /** A block for every arrow; it fills when that note is hit. */
    private static void lanes(boolean[][] f, int w, int h, Session.Player p, long now) {
        int n = p.part.lanes;
        for (int l = 0; l < n; l++) { int a = w * l / n + 1, b = w * (l + 1) / n - 1; if (lit(p, l, now)) fill(f, a, 0, b, h); else fill(f, a, h - 1, b, h); }
    }
    private static final float[] LEVEL = new float[64];
    private static void bars(boolean[][] f, int w, int h, long now) {
        int n = w / 4;
        double beat = Session.beat(), k = Math.exp(-(beat - Math.floor(beat)) * 4);
        for (int i = 0; i < n && i < 64; i++) {
            float want = (float) (k * .45 * (1 - i / (double) n));
            for (Session.Player p : Session.players.values()) for (int l = 0; l < p.part.lanes; l++) if (lit(p, l, now) && Math.abs((l + .5) / p.part.lanes - (i + .5) / n) < .5 / p.part.lanes + .06) want = 1;
            LEVEL[i] = Math.max(want, LEVEL[i] - .09f);
            fill(f, i * 4, h - Math.max(1, Math.round(LEVEL[i] * h)), i * 4 + 3, h);
        }
    }
    private static void face(boolean[][] f, int w, int h, Session.Player p, long now) {
        boolean sing = false;
        int dir = 0;
        long last = 0;
        for (int l = 0; l < p.part.lanes; l++) if (lit(p, l, now)) { sing = true; if (p.lit[l] > last) { last = p.lit[l]; dir = Performers.dir(l, p.part.lanes); } }
        boolean sad = p.missedAt != 0 && now - p.missedAt < 500_000_000L;
        int look = sing ? new int[]{-2, 0, 0, 2, 0}[dir] : 0, ex = w / 5, m = w / 2, e = Math.max(4, w / 8);
        for (int side = -1; side <= 1; side += 2) {
            int c = side < 0 ? ex : w - 1 - ex;
            if (sad) for (int y = 0; y < h; y++) { int d = Math.abs(y - h / 2); fill(f, c - side * (h / 2 - d) - 1, y, c - side * (h / 2 - d) + 1, y + 1); }
            else fill(f, c - e / 2 + look, sing && dir == 1 ? h / 3 : 0, c - e / 2 + look + e, Math.max(3, h * 3 / 5) + (sing && dir == 1 ? h / 3 : 0));
        }
        if (sing) { int half = dir == 2 || dir == 4 ? 3 : dir == 1 ? 2 : 4; fill(f, m - half + look, h / 5, m + half + look, h); for (int x = m - half + 1 + look; x < m + half - 1 + look; x++) for (int y = h / 5 + 1; y < h - 1; y++) f[x][y] = false; }
        else fill(f, m - 4, h - 2, m + 4, h - 1);
    }
    /** How far ahead you are, like the bar on screen. */
    private static void score(boolean[][] f, int w, int h, Session.Player me) {
        double a = 0, b = 0;
        boolean foe = false, bot = false;
        for (Session.Player p : Session.players.values()) if (p.side == me.side) a += p.score; else { b += p.score; foe = true; bot |= p.bot; }
        double share = !foe || bot ? me.health : a + b < 1 ? .5 : .5 + Math.max(-.5, Math.min(.5, (a - b) / Math.max(4000, (a + b) * .35)));
        fill(f, 0, 1, (int) Math.round(w * share), h - 1);
        fill(f, 0, 0, w, 1);
        fill(f, 0, h - 1, w, h);
    }

    // three wide, five high
    private static final String SIGNS = "0123456789ABCDEFGORSXY+-";
    private static final int[] ROWS = {075557, 026227, 071747, 071717, 055711, 074717, 074757, 071111, 075757, 075717, 025755, 065656, 034443, 065556, 074647, 074644, 034553, 075557, 065655, 034216, 055255, 055222, 002720, 000700};
    private static void word(boolean[][] f, String s, int w, int h) {
        int k = Math.max(1, Math.min(h / 5, w / Math.max(1, s.length() * 4))), x = (w - (s.length() * 4 - 1) * k) / 2, y = (h - 5 * k) / 2;
        for (char c : s.toCharArray()) {
            int i = SIGNS.indexOf(c);
            if (i >= 0) for (int r = 0; r < 5; r++) for (int q = 0; q < 3; q++) if ((ROWS[i] >> (4 - r) * 3 + (2 - q) & 1) != 0) fill(f, x + q * k, y + r * k, x + (q + 1) * k, y + (r + 1) * k);
            x += 4 * k;
        }
    }
    private HatLink() {}
}
