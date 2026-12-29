package dev.rhythmmod.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.rhythmmod.RhythmMod;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** How one player likes to move with one instrument: a style, and changes of their own to any pose. Other players see it too. */
public final class PoseSet {
    static final List<String> POSES = List.of("idle", "left", "down", "up", "right", "miss", "win", "lose");
    static final List<String> BONES = List.of("root", "body", "head", "right_arm", "left_arm", "right_leg", "left_leg", "instrument");
    static final List<String> STYLES = List.of("classic", "big", "chill", "rock", "dance", "cute", "robot");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public String style = "classic";
    /** pose, body part: turn x y z (degrees) and move x y z (pixels), added to the instrument's own animation */
    public Map<String, Map<String, float[]>> custom = new TreeMap<>();

    private static Map<String, PoseSet> mine = new TreeMap<>();
    static PoseSet of(String instrument) { return mine.computeIfAbsent(instrument, k -> new PoseSet()); }
    static void everywhere(String style) { for (String i : RhythmMod.INSTRUMENTS.keySet()) of(i).style = style; }

    float[] change(String pose, String bone, boolean make) {
        Map<String, float[]> m = custom.get(pose);
        if (m == null) { if (!make) return null; custom.put(pose, m = new TreeMap<>()); }
        float[] f = m.get(bone);
        if (f == null && make) m.put(bone, f = new float[6]);
        return f;
    }

    private static Path file() { return Config.dir().resolve("poses.json"); }
    static void load() {
        try {
            if (!Files.exists(file())) return;
            Map<String, PoseSet> m = GSON.fromJson(Files.readString(file()), new TypeToken<TreeMap<String, PoseSet>>() {}.getType());
            if (m == null) return;
            m.values().removeIf(java.util.Objects::isNull);
            m.values().forEach(PoseSet::tidy);
            mine = m;
        } catch (Exception e) { RhythmMod.LOG.warn("Couldn't read your poses: {}", e.toString()); }
    }
    static void save() { try { Files.createDirectories(Config.dir()); Files.writeString(file(), GSON.toJson(mine)); } catch (Exception e) { RhythmMod.LOG.warn("Couldn't save your poses: {}", e.toString()); } }

    private void tidy() {
        if (!STYLES.contains(style)) style = "classic";
        if (custom == null) custom = new TreeMap<>();
        custom.keySet().retainAll(POSES);
        custom.values().removeIf(java.util.Objects::isNull);
        for (Map<String, float[]> m : custom.values()) {
            m.keySet().retainAll(BONES);
            m.values().removeIf(f -> f == null || f.length != 6 || zero(f));
            for (float[] f : m.values()) for (int i = 0; i < 6; i++) f[i] = Float.isFinite(f[i]) ? Math.max(i < 3 ? -360 : -48, Math.min(i < 3 ? 360 : 48, f[i])) : 0;
        }
        custom.values().removeIf(Map::isEmpty);
    }
    private static boolean zero(float[] f) { for (float v : f) if (Math.abs(v) > .01f) return false; return true; }

    CompoundTag tag() {
        tidy();
        CompoundTag t = new CompoundTag(), c = new CompoundTag();
        t.putString("style", style);
        custom.forEach((p, m) -> { CompoundTag x = new CompoundTag(); m.forEach((b, f) -> { int[] v = new int[6]; for (int i = 0; i < 6; i++) v[i] = Math.round(f[i] * 10); x.putIntArray(b, v); }); c.put(p, x); });
        t.put("custom", c);
        return t;
    }
    static PoseSet read(CompoundTag t) {
        PoseSet s = new PoseSet();
        s.style = t.getString("style");
        CompoundTag c = t.getCompound("custom");
        for (String p : c.getAllKeys()) if (c.getTagType(p) == Tag.TAG_COMPOUND) for (String b : c.getCompound(p).getAllKeys()) { int[] v = c.getCompound(p).getIntArray(b); if (v.length == 6 && POSES.contains(p) && BONES.contains(b)) { float[] f = s.change(p, b, true); for (int i = 0; i < 6; i++) f[i] = v[i] / 10f; } }
        s.tidy();
        return s;
    }

    // ---------------------------------------------------------------- styles

    /** How much of a move the body makes: arms stay on the strings whatever the style. */
    float gain(String bone) {
        if (bone.endsWith("arm") || bone.equals("instrument")) return 1;
        return switch (style) { case "big" -> 1.6f; case "chill" -> .45f; case "rock" -> 1.15f; case "dance" -> .8f; case "cute" -> .7f; default -> 1; };
    }
    private static final Map<String, Map<String, float[]>> EXTRA = new HashMap<>();
    private static void extra(String style, String pose, Object... v) { Map<String, float[]> m = EXTRA.computeIfAbsent(style + "/" + pose, k -> new HashMap<>()); for (int i = 0; i < v.length; i += 7) { float[] f = new float[6]; for (int k = 0; k < 6; k++) f[k] = ((Number) v[i + 1 + k]).floatValue(); m.put((String) v[i], f); } }
    static {
        extra("rock", "left", "head", 26, 0, -8, 0, 0, 0, "right_leg", -14, 0, 10, 0, 0, 0, "left_leg", 10, 0, -8, 0, 0, 0);
        extra("rock", "right", "head", 26, 0, 8, 0, 0, 0, "left_leg", -14, 0, -10, 0, 0, 0, "right_leg", 10, 0, 8, 0, 0, 0);
        extra("rock", "down", "head", 34, 0, 0, 0, 0, 0, "right_leg", 0, 0, 12, 0, 0, 0, "left_leg", 0, 0, -12, 0, 0, 0);
        extra("rock", "up", "head", -14, 0, 0, 0, 0, 0, "right_leg", -40, 0, 4, 0, 0, 0, "body", -6, 0, 0, 0, 0, 0);
        extra("dance", "left", "root", 0, 24, 0, 1.5, 0, 0, "right_leg", -10, 0, 34, 0, 0, 0, "head", 0, 14, -8, 0, 0, 0);
        extra("dance", "right", "root", 0, -24, 0, -1.5, 0, 0, "left_leg", -10, 0, -34, 0, 0, 0, "head", 0, -14, 8, 0, 0, 0);
        extra("dance", "down", "right_leg", -28, 0, 14, 0, 0, 0, "left_leg", 22, 0, -10, 0, 0, 0, "body", 0, 18, 0, 0, 0, 0);
        extra("dance", "up", "root", 0, 0, 0, 0, 2.5, 0, "right_leg", 0, 0, 24, 0, 0, 0, "left_leg", 0, 0, -24, 0, 0, 0);
        extra("cute", "left", "head", 0, 0, -18, 0, 0, 0, "root", 0, 0, 0, 0, 1.6, 0, "left_leg", 32, 0, 0, 0, 0, 0);
        extra("cute", "right", "head", 0, 0, 18, 0, 0, 0, "root", 0, 0, 0, 0, 1.6, 0, "right_leg", 32, 0, 0, 0, 0, 0);
        extra("cute", "down", "head", 0, 0, 14, 0, 0, 0, "right_leg", 0, 0, -5, 0, 0, 0, "left_leg", 0, 0, 5, 0, 0, 0);
        extra("cute", "up", "head", 0, 0, -10, 0, 0, 0, "root", 0, 0, 0, 0, 2, 0, "right_leg", 24, 0, 0, 0, 0, 0, "left_leg", 24, 0, 0, 0, 0, 0);
    }
    /** What the style and the player's own changes add to a body part in a pose. Null = nothing. */
    float[] added(String pose, String bone) {
        Map<String, float[]> e = EXTRA.get(style + "/" + pose);
        float[] a = e == null ? null : e.get(bone), b = change(pose, bone, false);
        if (a == null || b == null) return a == null ? b : a;
        float[] o = new float[6];
        for (int i = 0; i < 6; i++) o[i] = a[i] + b[i];
        return o;
    }
}
