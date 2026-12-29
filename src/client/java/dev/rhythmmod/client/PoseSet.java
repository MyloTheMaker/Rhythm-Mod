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
    static final List<String> POSES = List.of("idle", "left", "down", "up", "right", "middle", "miss", "win", "lose");
    static final List<String> BONES = List.of("root", "body", "head", "right_arm", "left_arm", "right_leg", "left_leg", "instrument");
    static final List<String> STYLES = List.of("classic", "big", "chill", "rock", "dance", "cute", "robot");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public String style = "classic";
    /** pose, body part: turn x y z (degrees) and move x y z (pixels), added to the instrument's own animation */
    public Map<String, Map<String, float[]>> custom = new TreeMap<>();

    /** One moment of a player's own animation. Ease = how it goes on to the next one. */
    public static final class Key { public float t; public String ease = "smooth"; public Map<String, float[]> bones = new TreeMap<>(); }
    /** A player's own animation of a pose. Times are in seconds, or in beats for the one between notes. */
    public static final class Move {
        public float length = 1, hold = .12f;
        /** starts from standing still instead of from the mod's own animation */
        public boolean alone;
        public List<Key> keys = new java.util.ArrayList<>();
        Key near(float t) { for (Key k : keys) if (Math.abs(k.t - t) < .02f) return k; return null; }
        void sort() { keys.sort(java.util.Comparator.comparingDouble(k -> k.t)); }
        /** How far a body part is moved at a time; loops for the one between notes. */
        void at(String bone, float t, boolean loop, float[] out) {
            if (keys.isEmpty()) return;
            Key a = null, b = null;
            for (Key k : keys) if (k.t <= t) a = k; else { b = k; break; }
            float from = a == null ? 0 : a.t, to = b == null ? length : b.t;
            if (loop && keys.size() > 1) { if (a == null) { a = keys.get(keys.size() - 1); from = a.t - length; } if (b == null) { b = keys.get(0); to = length + b.t; } }
            if (a == null) a = b;
            if (b == null) b = a;
            float f = to - from < 1e-4f ? 1 : Math.max(0, Math.min(1, (t - from) / (to - from)));
            f = switch (a.ease) { case "straight" -> f; case "snap" -> f < 1 ? 0 : 1; case "bounce" -> { float x = f - 1; yield 1 + 2.7f * x * x * x + 1.7f * x * x; } default -> f * f * (3 - 2 * f); };
            float[] x = a.bones.get(bone), y = b.bones.get(bone);
            for (int i = 0; i < 6; i++) { float p = x == null ? 0 : x[i], q = y == null ? 0 : y[i]; out[i] += p + (q - p) * f; }
        }
        Move copy() { return unpack(pack()); }
        /** As numbers, for other players and for the clipboard. */
        int[] pack() {
            it.unimi.dsi.fastutil.ints.IntArrayList l = new it.unimi.dsi.fastutil.ints.IntArrayList();
            l.add(alone ? 1 : 0); l.add(Math.round(length * 1000)); l.add(Math.round(hold * 1000)); l.add(keys.size());
            for (Key k : keys) {
                int mask = 0;
                for (int i = 0; i < BONES.size(); i++) if (k.bones.containsKey(BONES.get(i))) mask |= 1 << i;
                l.add(Math.round(k.t * 1000));
                l.add(Math.max(0, EASES.indexOf(k.ease)) << 8 | mask);
                for (int i = 0; i < BONES.size(); i++) if ((mask >> i & 1) != 0) { float[] f = k.bones.get(BONES.get(i)); for (int j = 0; j < 6; j += 2) l.add(Math.round(f[j] * 10) << 16 | Math.round(f[j + 1] * 10) & 0xFFFF); }
            }
            return l.toIntArray();
        }
        static Move unpack(int[] v) {
            try {
                Move m = new Move();
                m.alone = v[0] == 1; m.length = v[1] / 1000f; m.hold = v[2] / 1000f;
                int at = 4;
                for (int n = Math.min(KEYS, v[3]); n > 0; n--) {
                    Key k = new Key();
                    k.t = v[at++] / 1000f;
                    int x = v[at++];
                    k.ease = EASES.get(x >> 8 & 3);
                    for (int i = 0; i < BONES.size(); i++) if ((x >> i & 1) != 0) { float[] f = new float[6]; for (int j = 0; j < 6; j += 2) { int p = v[at++]; f[j] = (p >> 16) / 10f; f[j + 1] = (short) p / 10f; } k.bones.put(BONES.get(i), f); }
                    m.keys.add(k);
                }
                return m.tidy() ? m : null;
            } catch (IndexOutOfBoundsException e) { return null; }
        }
        /** False = nothing in it. */
        boolean tidy() {
            if (keys == null) keys = new java.util.ArrayList<>();
            length = Float.isFinite(length) ? Math.max(.2f, Math.min(LONGEST, length)) : 1;
            hold = Float.isFinite(hold) ? Math.max(0, Math.min(length, hold)) : .12f;
            keys.removeIf(k -> k == null || k.bones == null || !Float.isFinite(k.t));
            sort();
            while (keys.size() > KEYS) keys.remove(keys.size() - 1);
            for (Key k : keys) { k.t = Math.max(0, Math.min(length, k.t)); if (!EASES.contains(k.ease)) k.ease = "smooth"; k.bones.keySet().retainAll(BONES); limit(k.bones); }
            return alone || !keys.isEmpty();
        }
    }
    static final int KEYS = 16;
    static final float LONGEST = 16;
    static final List<String> EASES = List.of("smooth", "straight", "snap", "bounce");
    /** pose: the player's own animation of it */
    public Map<String, Move> moves = new TreeMap<>();
    float length(String pose, Anim.Clip c) { Move m = moves.get(pose); return m == null ? c.length : m.length; }
    /** Everything but this pose's own animation: what the animator's sliders start from. */
    PoseSet without(String pose) {
        PoseSet s = new PoseSet();
        s.style = style.equals("robot") ? "classic" : style;
        s.custom = custom;
        s.moves = new TreeMap<>(moves);
        Move m = s.moves.remove(pose);
        if (m != null && m.alone) { Move x = new Move(); x.alone = true; x.length = m.length; s.moves.put(pose, x); }
        return s;
    }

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
            limit(m);
        }
        custom.values().removeIf(Map::isEmpty);
        if (moves == null) moves = new TreeMap<>();
        moves.keySet().retainAll(POSES);
        moves.values().removeIf(m -> m == null || !m.tidy());
    }
    private static void limit(Map<String, float[]> m) {
        m.values().removeIf(f -> f == null || f.length != 6 || zero(f));
        for (float[] f : m.values()) for (int i = 0; i < 6; i++) f[i] = Float.isFinite(f[i]) ? Math.max(i < 3 ? -720 : -48, Math.min(i < 3 ? 720 : 48, f[i])) : 0;
    }
    private static boolean zero(float[] f) { for (float v : f) if (Math.abs(v) > .01f) return false; return true; }

    CompoundTag tag() {
        tidy();
        CompoundTag t = new CompoundTag(), c = new CompoundTag();
        t.putString("style", style);
        custom.forEach((p, m) -> { CompoundTag x = new CompoundTag(); m.forEach((b, f) -> { int[] v = new int[6]; for (int i = 0; i < 6; i++) v[i] = Math.round(f[i] * 10); x.putIntArray(b, v); }); c.put(p, x); });
        t.put("custom", c);
        if (!moves.isEmpty()) { CompoundTag m = new CompoundTag(); moves.forEach((p, v) -> m.putIntArray(p, v.pack())); t.put("moves", m); }
        return t;
    }
    static PoseSet read(CompoundTag t) {
        PoseSet s = new PoseSet();
        s.style = t.getString("style");
        CompoundTag c = t.getCompound("custom");
        for (String p : c.getAllKeys()) if (c.getTagType(p) == Tag.TAG_COMPOUND) for (String b : c.getCompound(p).getAllKeys()) { int[] v = c.getCompound(p).getIntArray(b); if (v.length == 6 && POSES.contains(p) && BONES.contains(b)) { float[] f = s.change(p, b, true); for (int i = 0; i < 6; i++) f[i] = v[i] / 10f; } }
        CompoundTag m = t.getCompound("moves");
        for (String p : m.getAllKeys()) if (POSES.contains(p)) { Move v = Move.unpack(m.getIntArray(p)); if (v != null) s.moves.put(p, v); }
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
        extra("rock", "middle", "root", 0, 0, -10, 0, 0, 0, "head", 20, 0, 0, 0, 0, 0, "right_leg", -30, 0, 0, 0, 0, 0, "left_leg", 30, 0, 0, 0, 0, 0);
        extra("dance", "middle", "root", 0, 40, 0, 0, 0, 0, "head", 0, -30, 0, 0, 0, 0);
        extra("cute", "middle", "head", 0, 0, 16, 0, 0, 0, "left_leg", 45, 0, 0, 0, 0, 0);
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
    float[] added(String pose, String bone, float t) {
        Move m = moves.get(pose);
        Map<String, float[]> e = m != null && m.alone ? null : EXTRA.get(style + "/" + pose);
        float[] a = e == null ? null : e.get(bone), b = change(pose, bone, false);
        if (m == null || m.keys.isEmpty()) { if (a == null || b == null) return a == null ? b : a; }
        float[] o = new float[6];
        for (int i = 0; i < 6; i++) o[i] = (a == null ? 0 : a[i]) + (b == null ? 0 : b[i]);
        if (m != null) m.at(bone, t, pose.equals("idle"), o);
        return o;
    }
}
