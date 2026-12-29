package dev.rhythmmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rhythmmod.RhythmMod;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Animation files the way Blockbench saves them for Bedrock. config/rhythmmod/animations/INSTRUMENT.animation.json replaces the mod's own. */
public final class Anim {
    /** time in seconds, then x y z */
    private record Channel(float[][] keys) {
        void at(float t, float[] out) {
            float[] a = keys[0];
            if (t <= a[0]) { out[0] = a[1]; out[1] = a[2]; out[2] = a[3]; return; }
            for (int i = 1; i < keys.length; i++) {
                float[] b = keys[i];
                if (t <= b[0]) { float f = (t - a[0]) / Math.max(1e-5f, b[0] - a[0]); f = f * f * (3 - 2 * f); for (int k = 0; k < 3; k++) out[k] = a[k + 1] + (b[k + 1] - a[k + 1]) * f; return; }
                a = b;
            }
            out[0] = a[1]; out[1] = a[2]; out[2] = a[3];
        }
    }
    public static final class Clip { public float length = 1; final Map<String, Channel[]> bones = new HashMap<>(); }

    public final Map<String, Clip> clips = new HashMap<>();
    private static final Map<String, Anim> LOADED = new HashMap<>();
    private static final Map<String, JsonObject> INFO = new HashMap<>();
    static void clear() { LOADED.clear(); INFO.clear(); }

    public static Anim of(String instrument) { return LOADED.computeIfAbsent(instrument, Anim::load); }
    /** Where the instrument goes and what's in each hand. */
    public static JsonObject info(String instrument) {
        return INFO.computeIfAbsent(instrument, i -> {
            try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(RhythmMod.id("instruments/" + i + ".json"))) { return JsonParser.parseReader(r).getAsJsonObject(); }
            catch (Exception e) { RhythmMod.LOG.error("Instrument {}", i, e); return new JsonObject(); }
        });
    }

    private static Anim load(String id) {
        Anim a = new Anim();
        ResourceLocation at = RhythmMod.id("animations/" + id + ".animation.json");
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(at)) { a.read(JsonParser.parseReader(r).getAsJsonObject()); } catch (Exception e) { RhythmMod.LOG.error("Animations of {}", id, e); }
        Path own = Config.dir().resolve("animations").resolve(id + ".animation.json");
        if (Files.isRegularFile(own)) try { a.read(JsonParser.parseString(Files.readString(own)).getAsJsonObject()); } catch (Exception e) { RhythmMod.LOG.warn("Your own animations for {} can't be read: {}", id, e.toString()); }
        return a;
    }

    private void read(JsonObject o) {
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("animations").entrySet()) {
            JsonObject j = e.getValue().getAsJsonObject();
            Clip c = new Clip();
            if (j.has("animation_length")) c.length = Math.max(.05f, j.get("animation_length").getAsFloat());
            if (j.has("bones")) for (Map.Entry<String, JsonElement> b : j.getAsJsonObject("bones").entrySet()) {
                JsonObject x = b.getValue().getAsJsonObject();
                Channel[] ch = {channel(x.get("rotation")), channel(x.get("position"))};
                c.bones.put(b.getKey().replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT), ch);
            }
            clips.put(e.getKey().substring(e.getKey().lastIndexOf('.') + 1), c);
        }
    }

    private static Channel channel(JsonElement e) {
        if (e == null) return null;
        List<float[]> k = new ArrayList<>();
        if (e.isJsonObject() && !e.getAsJsonObject().has("vector")) {
            for (Map.Entry<String, JsonElement> x : e.getAsJsonObject().entrySet()) { float[] v = vector(x.getValue()); if (v != null) try { k.add(new float[]{Float.parseFloat(x.getKey()), v[0], v[1], v[2]}); } catch (NumberFormatException ignored) {} }
            k.sort((p, q) -> Float.compare(p[0], q[0]));
        } else { float[] v = vector(e); if (v != null) k.add(new float[]{0, v[0], v[1], v[2]}); }
        return k.isEmpty() ? null : new Channel(k.toArray(new float[0][]));
    }
    private static float[] vector(JsonElement e) {
        if (e.isJsonObject()) { JsonObject o = e.getAsJsonObject(); for (String s : new String[]{"post", "vector", "pre"}) if (o.has(s)) return vector(o.get(s)); return null; }
        try {
            if (e.isJsonPrimitive()) { float v = e.getAsFloat(); return new float[]{v, v, v}; }
            JsonArray a = e.getAsJsonArray();
            return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
        } catch (RuntimeException x) { return null; } // formulas aren't supported
    }

    /** A whole pose: rotation (degrees) and position for each bone. */
    public static final class Pose {
        final Map<String, float[]> bones = new HashMap<>();
        private static final float[] NONE = new float[6];
        float[] get(String b) { return bones.getOrDefault(b, NONE); }
        /** Mixes a clip in, on the bones it has, the way this player likes it. */
        void mix(Clip c, float t, float weight, PoseSet s, String pose) { mix(c, t, t, weight, s, pose); }
        /** t = where in the mod's clip, own = where in the player's own animation of it */
        void mix(Clip c, float t, float own, float weight, PoseSet s, String pose) {
            float[] v = new float[3];
            PoseSet.Move mv = s.moves.get(pose);
            boolean alone = mv != null && mv.alone, idle = pose.equals("idle");
            if (alone && idle) t = 0;
            boolean robot = s.style.equals("robot");
            for (String name : PoseSet.BONES) {
                Channel[] ch = alone && !idle ? null : c.bones.get(name);
                float[] more = s.added(pose, name, own);
                if (ch == null && more == null) continue;
                float[] b = bones.computeIfAbsent(name, k -> new float[6]);
                float gain = pose.equals("idle") ? 1 : s.gain(name);
                for (int i = 0; i < 2; i++) {
                    if ((ch == null || ch[i] == null) && more == null) continue;
                    boolean has = ch != null && ch[i] != null;
                    if (has) ch[i].at(t, v);
                    for (int k = 0; k < 3; k++) {
                        float now = b[i * 3 + k], to = has ? now + (v[k] - now) * gain : now;
                        if (more != null) to += more[i * 3 + k];
                        if (robot && i == 0) to = Math.round(to / 22.5f) * 22.5f;
                        b[i * 3 + k] = now + (to - now) * (robot ? weight > .4f ? 1 : 0 : weight);
                    }
                }
            }
        }
    }
}
