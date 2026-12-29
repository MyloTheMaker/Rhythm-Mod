package dev.rhythmmod.song;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A level from A Dance of Fire and Ice with everything that happens in it: the path, and what its maker did to the tiles, the camera, the
 * background, the decorations and the picture as a whole. Ask it to go to a moment and read what things look like then. Forward is quick;
 * going back starts over. One unit is one tile, y goes up, angles are in degrees. Knows nothing about drawing.
 */
public final class Level {
    // ---------------------------------------------------------------- the path

    /** how many tiles; the planets stand on tile i from time[i] on */
    public final int n;
    /** three = a third planet comes along */
    public final boolean[] three;
    private final double[] lead;
    public final double[] time, bpm, x, y, exit, turn, radius;
    /** auto = the game plays this one by itself */
    public final boolean[] cw, mid, auto;
    /** 1 = twirl, 2 = faster, 3 = slower, 4 = checkpoint, 5 = hold */
    public final int[] icon;
    /** how long a tile is held (ms), 0 = a tap */
    public final double[] hold;
    public final JsonObject settings;

    /** What colour a tile is; it may change with time. */
    public record Look(String type, int a, int b, double sec, int pulse, double length, String style) {}

    private static JsonObject obj(JsonElement e) { return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject(); }
    private static JsonArray arr(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray(); }
    private static double num(JsonElement e, double d) { try { if (e == null || !e.isJsonPrimitive()) return d; if (e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean() ? 1 : 0; double v = e.getAsDouble(); return Double.isFinite(v) ? v : d; } catch (NumberFormatException x) { return d; } }
    private static double num(JsonObject o, String k, double d) { return num(o.get(k), d); }
    private static String str(JsonObject o, String k, String d) { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() ? e.getAsString() : d; }
    private static boolean yes(JsonObject o, String k, boolean d) { JsonElement e = o.get(k); if (e == null || !e.isJsonPrimitive()) return d; String s = e.getAsString(); return s.equalsIgnoreCase("true") || s.equals("Enabled") || s.equals("1"); }
    /** one of a pair; a plain number counts for both, and null means "leave it" */
    private static double two(JsonObject o, String k, int i, double d) { JsonElement e = o.get(k); if (e == null) return d; if (e.isJsonArray()) return i < e.getAsJsonArray().size() ? num(e.getAsJsonArray().get(i), d) : d; return num(e, d); }
    private static boolean has(JsonObject o, String k) { return o.has(k) && !o.get(k).isJsonNull() && !yes(obj(o.get("disabled")), k, false); }
    public static int color(String s, int d) { try { s = s.replace("#", "").trim(); return s.length() < 6 ? d : (int) Long.parseLong(s.substring(0, 6), 16); } catch (RuntimeException e) { return d; } }
    private static double alpha(String s) { try { s = s.replace("#", "").trim(); return s.length() == 8 ? Integer.parseInt(s.substring(6), 16) / 255.0 : 1; } catch (RuntimeException e) { return 1; } }
    private static double turnOf(double a) { return ((a % 360) + 360) % 360; }

    public static double[] angles(JsonObject o) {
        if (o.has("angleData")) { JsonArray a = arr(o, "angleData"); double[] d = new double[a.size()]; double was = 0;
            for (int i = 0; i < d.length; i++) {
                double v = num(a.get(i), 0);
                // corners of five and seven sided shapes are saved as a number that means "so much further than the last one"
                d[i] = v == 555 ? turnOf(was + 72) : v == 666 ? turnOf(was - 72) : v == 777 ? turnOf(was + 52) : v == 888 ? turnOf(was - 52) : v;
                was = v == 999 ? turnOf(was + 180) : d[i];
            }
            return d; }
        String path = str(o, "pathData", ""), way = "RpJEToUqGQHWLxNZFVDYBCMA", more = "56789hjty";
        double[] by = {72, -72, 52, -52, -30, 120, -120, 60, 300}, d = new double[path.length()];
        double last = 0;
        for (int i = 0; i < d.length; i++) {
            char c = path.charAt(i);
            if (c == '!') { d[i] = 999; last += 180; continue; }
            int k = way.indexOf(c), m = more.indexOf(c);
            last = d[i] = k >= 0 ? k * 15 : m >= 0 ? turnOf(last + by[m]) : last;
        }
        return d;
    }

    private record Ev(double time, int floor, String type, JsonObject a, double beat, int rank) {}
    private final List<Ev> events = new ArrayList<>();

    public Level(JsonObject o) {
        settings = obj(o.get("settings"));
        double[] ang = angles(o);
        n = ang.length + 1;
        time = new double[n]; bpm = new double[n]; x = new double[n]; y = new double[n]; exit = new double[n]; turn = new double[n]; hold = new double[n]; radius = new double[n];
        cw = new boolean[n]; mid = new boolean[n]; auto = new boolean[n]; three = new boolean[n]; lead = new double[n]; icon = new int[n];
        List<List<JsonObject>> acts = new ArrayList<>();
        for (int i = 0; i < n; i++) acts.add(null);
        for (JsonElement e : arr(o, "actions")) { JsonObject a = obj(e); int f = (int) num(a, "floor", 0); if (f < 0 || f >= n || !yes(a, "active", true)) continue; if (acts.get(f) == null) acts.set(f, new ArrayList<>()); acts.get(f).add(a); }
        for (int i = 0; i < n; i++) if (acts.get(i) == null) acts.set(i, List.of());

        for (Prop p : new Prop[]{tx = new Prop(n, 0), ty = new Prop(n, 0), tr = new Prop(n, 0), tsx = new Prop(n, 1), tsy = new Prop(n, 1), to = new Prop(n, 1)}) props.add(p);
        baseR = new double[n]; baseS = new double[n]; baseO = new double[n];
        Arrays.fill(baseS, 1);
        Arrays.fill(baseO, 1);

        double b = Math.max(1, num(settings, "bpm", 100)), ms = num(settings, "offset", 0), dir = 0, px = 0, py = 0, size = 1, rot = 0, sc = 1, op = 1;
        boolean right = true, alone = false;
        int planets = 2;
        for (int i = 0; i < n; i++) {
            double pause = 0, held = 0, came = turnOf(dir + 180), leaves = i < n - 1 ? ang[i] : dir;
            boolean hop = leaves == 999, hopped = i > 0 && mid[i - 1];
            double plain = hop ? 0 : turnOf(came - leaves);
            if (plain < .001 && !hop) plain = 360;
            List<JsonObject> speeds = new ArrayList<>();
            for (JsonObject a : acts.get(i)) switch (str(a, "eventType", "")) {
                case "Twirl" -> { right = !right; icon[i] = 1; }
                case "SetSpeed" -> speeds.add(a);
                case "Pause" -> { if (!hop) pause += Math.max(0, num(a, "duration", 0)); }
                case "FreeRoam" -> { int d = (int) num(a, "duration", 0); if (d >= 2) pause += Math.max(plain / 180, d - plain / 180); }
                case "AutoPlayTiles" -> alone = yes(a, "enabled", false);
                case "Hold" -> { held = Math.max(0, (int) num(a, "duration", 0)) * 2; pause += held; if (icon[i] == 0) icon[i] = 5; held = Math.max(held, .001); }
                case "Checkpoint" -> { if (icon[i] == 0) icon[i] = 4; }
                case "ScaleRadius" -> size = Math.max(.05, num(a, "scale", 100) / 100);
                case "MultiPlanet" -> planets = str(a, "planets", "2").startsWith("3") || str(a, "planets", "").startsWith("Three") ? 3 : 2;
                case "PositionTrack" -> {
                    if (yes(a, "editorOnly", false)) break;
                    double dx = two(a, "positionOffset", 0, 0), dy = two(a, "positionOffset", 1, 0);
                    int at = ref(a.get("relativeTo"), i, i);
                    if (at != i && at >= 0 && at < i) { px = x[at]; py = y[at]; }
                    boolean one = yes(a, "justThisTile", false);
                    if (has(a, "rotation")) { baseR[i] = num(a, "rotation", 0); if (!one) rot = baseR[i]; }
                    if (has(a, "scale")) { baseS[i] = two(a, "scale", 0, 100) / 100; if (!one) sc = baseS[i]; }
                    if (has(a, "opacity")) { baseO[i] = num(a, "opacity", 100) / 100; if (!one) op = baseO[i]; }
                    if (one) { tx.v[i] = dx; ty.v[i] = dy; } else { px += dx; py += dy; }
                }
                default -> { }
            }
            auto[i] = alone; three[i] = planets == 3;
            double here = b;
            if (!speeds.isEmpty()) {
                double was = b, arc = hop ? 360 : turnOf((right ? 1 : -1) * (came - leaves));
                if (arc < .06) arc = 360;
                // a tile can change its speed on the way: what counts is how long all of it takes
                speeds.sort(Comparator.comparingDouble(a -> num(a, "angleOffset", 0)));
                double took = num(speeds.get(0), "angleOffset", 0) / 180 * 60000 / b;
                boolean within = false;
                for (int k = 0; k < speeds.size(); ) {
                    double at = num(speeds.get(k), "angleOffset", 0);
                    int e = k;
                    for (; e < speeds.size() && num(speeds.get(e), "angleOffset", 0) == at; e++) { JsonObject a = speeds.get(e); double v = str(a, "speedType", "Bpm").equals("Multiplier") ? b * num(a, "bpmMultiplier", 1) : num(a, "beatsPerMinute", b); if (v > 0) b = v; }
                    double till = e < speeds.size() ? num(speeds.get(e), "angleOffset", 0) : arc;
                    if (till == 0) till = arc;
                    took += (till - at) / 180 * 60000 / b;
                    within |= at > 0 && at <= arc;
                    k = e;
                }
                here = within && took > 0 ? 60000 / took * (arc / 180) : b;
                if (icon[i] != 1 && Math.abs(b - was) > was * .02) icon[i] = b > was ? 2 : 3;
            }
            if (baseR[i] == 0) baseR[i] = rot;
            if (baseS[i] == 1) baseS[i] = sc;
            if (baseO[i] == 1) baseO[i] = op;
            x[i] = px; y[i] = py; bpm[i] = here; cw[i] = right; radius[i] = size;
            if (i == n - 1) { time[i] = ms; exit[i] = dir; turn[i] = right ? -360 : 360; break; }
            double next = ang[i], go;
            if (next == 999) { mid[i] = true; dir = turnOf(dir + 180); go = 0; } // hop straight back
            else {
                go = turnOf((right ? 1 : -1) * (dir + 180 - next));
                if (planets == 3 && !hopped) { go = turnOf(go - 60); lead[i] = right ? -60 : 60; }
                if (go < .001) go = 360;
                dir = next;
            }
            double beats = go / 180 + pause;
            if (i == 0) { time[0] = ms - beats * 60000 / here; time[1] = ms; } else { time[i] = ms; ms += beats * 60000 / here; }
            if (held > 0) hold[i] = beats * 60000 / here;
            exit[i] = dir;
            // whole turns more while it waits, so that it still lands on the next tile
            turn[i] = (right ? -1 : 1) * (go + Math.round(pause / 2) * 360);
            px += Math.cos(Math.toRadians(dir)) * size; py += Math.sin(Math.toRadians(dir)) * size;
        }

        // ------------------------------------------------ what each tile looks like from the start
        look = new Look[n]; lookFrom = new Look[n]; lookAt = new double[n]; lookLen = new double[n]; comes = new String[n]; goes = new String[n]; ahead = new double[n]; behind = new double[n];
        Look l = look(settings, new Look("Single", 0xDEBB7B, 0xFFFFFF, 2, 0, 10, "Standard"));
        String in = str(settings, "trackAnimation", "None"), out = str(settings, "trackDisappearAnimation", "None");
        double ah = num(settings, "beatsAhead", 3), be = num(settings, "beatsBehind", 4);
        for (int i = 0; i < n; i++) {
            for (JsonObject a : acts.get(i)) {
                if (str(a, "eventType", "").equals("ColorTrack")) l = look(a, l);
                if (str(a, "eventType", "").equals("AnimateTrack")) { if (has(a, "trackAnimation")) { in = str(a, "trackAnimation", in); ah = num(a, "beatsAhead", ah); } if (has(a, "trackDisappearAnimation")) { out = str(a, "trackDisappearAnimation", out); be = num(a, "beatsBehind", be); } }
            }
            look[i] = l; comes[i] = in; goes[i] = out; ahead[i] = ah; behind[i] = be;
        }
        firstLook = look.clone();

        // ------------------------------------------------ decorations: a list of their own, or among the actions in older levels
        List<JsonObject> ds = new ArrayList<>();
        for (JsonElement e : arr(o, "decorations")) ds.add(obj(e));
        for (List<JsonObject> q : acts) for (JsonObject a : q) if (str(a, "eventType", "").matches("AddDecoration|AddText|AddObject")) ds.add(a);
        for (JsonObject a : ds) if (decos.size() < 6000 && yes(a, "visible", true) | true) decos.add(new Deco(a, decos.size()));
        dp = new Prop(decos.size() * Deco.W, 0);
        props.add(dp);
        for (Deco d : decos) for (String t : d.tags) tagged.computeIfAbsent(t, k -> new ArrayList<>()).add(d);

        // ------------------------------------------------ events
        Set<String> never = new HashSet<>();
        for (List<JsonObject> q : acts) for (JsonObject a : q) if (str(a, "eventType", "").equals("SetConditionalEvents")) for (String k : new String[]{"earlyPerfectTag", "latePerfectTag", "barelyTag", "veryEarlyTag", "veryLateTag", "missTag", "tooEarlyTag", "tooLateTag", "lossTag", "onCheckpointTag"}) if (!str(a, k, "NONE").equals("NONE")) never.addAll(List.of(str(a, k, "").split("\\s+")));
        int rank = 0;
        for (int i = 0; i < n && events.size() < 500_000; i++) for (JsonObject a : acts.get(i)) {
            String type = str(a, "eventType", "");
            if (!SHOWN.contains(type)) continue;
            List<String> tags = List.of(str(a, "eventTag", "").split("\\s+"));
            if (tags.stream().anyMatch(t -> !t.isEmpty() && never.contains(t))) continue;
            double beat = 60000 / bpm[i], off = num(a, "angleOffset", 0) / 180 * beat;
            events.add(new Ev(i == 0 && off == 0 ? -1e8 : time[i] + off, i, type, a, beat, rank++));
            for (JsonObject r : acts.get(i)) {
                if (!str(r, "eventType", "").equals("RepeatEvents")) continue;
                boolean mine = false;
                for (String t : str(r, "tag", "").split("\\s+")) mine |= !t.isEmpty() && tags.contains(t);
                if (!mine) continue;
                if (str(r, "repeatType", "Beat").equals("Floor")) { int m = Math.min(4000, (int) num(r, "floorCount", 1)); for (int k = 1; k <= m && i + k < n; k++) events.add(new Ev(time[i + k] + num(a, "angleOffset", 0) / 180 * 60000 / bpm[i + k], yes(r, "executeOnCurrentFloor", false) ? i + k : i, type, a, 60000 / bpm[i + k], rank++)); }
                else { int m = Math.min(4000, (int) num(r, "repetitions", 1)); double gap = Math.max(.01, num(r, "interval", 1)); for (int k = 1; k <= m; k++) events.add(new Ev(time[i] + off + k * gap * beat, i, type, a, beat, rank++)); }
            }
        }
        events.sort(Comparator.comparingDouble(Ev::time).thenComparingInt(Ev::rank));
        for (Prop p : new Prop[]{cam, planet, fx, bloom, tile}) props.add(p);
        firstX = tx.v.clone(); firstY = ty.v.clone();
        reset();
    }
    private static final Set<String> SHOWN = Set.of("MoveTrack", "RecolorTrack", "MoveCamera", "CustomBackground", "Flash", "SetFilter", "HallOfMirrors", "ShakeScreen", "Bloom", "ScreenTile", "ScreenScroll", "MoveDecorations", "SetText", "ScalePlanets", "SetObject");

    private int ref(JsonElement e, int here, int d) {
        if (e == null || !e.isJsonArray() || e.getAsJsonArray().size() < 2) return d;
        int k = (int) num(e.getAsJsonArray().get(0), 0);
        return Math.max(0, Math.min(n - 1, switch (e.getAsJsonArray().get(1).getAsString()) { case "Start" -> k; case "End" -> n - 1 + k; default -> here + k; }));
    }
    private static Look look(JsonObject a, Look l) {
        int pulse = switch (str(a, "trackColorPulse", l.pulse == 1 ? "Forward" : l.pulse == -1 ? "Backward" : "None")) { case "Forward" -> 1; case "Backward" -> -1; default -> 0; };
        return new Look(str(a, "trackColorType", l.type), color(str(a, "trackColor", ""), l.a), color(str(a, "secondaryTrackColor", ""), l.b), Math.max(.02, num(a, "trackColorAnimDuration", l.sec)), pulse, Math.max(1, num(a, "trackPulseLength", l.length)), str(a, "trackStyle", l.style));
    }

    // ---------------------------------------------------------------- things that move

    private static final class Tween { double from, to, start, len; String ease; double at(double t) { return len <= 0 || t >= start + len ? to : from + (to - from) * Ease.at(ease, (t - start) / len); } }
    /** A row of numbers, each of which may be on its way somewhere. */
    public static final class Prop {
        public final double[] v;
        private final Tween[] by;
        Prop(int n, double d) { v = new double[n]; by = new Tween[n]; Arrays.fill(v, d); }
    }
    private record Going(Prop p, int i, Tween w) {}
    private final List<Prop> props = new ArrayList<>();
    private final List<Going> active = new ArrayList<>();
    private void go(Prop p, int i, double to, Ev e, double len, String ease) {
        if (Double.isNaN(to)) return;
        if (len <= 0) { p.v[i] = to; p.by[i] = null; return; }
        Tween w = new Tween();
        w.from = p.by[i] == null ? p.v[i] : p.by[i].at(e.time);
        w.to = to; w.start = e.time; w.len = len; w.ease = ease;
        p.by[i] = w;
        active.add(new Going(p, i, w));
    }

    private final Prop tx, ty, tr, tsx, tsy, to, dp, cam = new Prop(4, 0), planet = new Prop(2, 1), fx = new Prop(FILTERS.size(), 0), bloom = new Prop(2, 0), tile = new Prop(2, 1);
    private final double[] baseR, baseS, baseO, firstX, firstY;
    private final Look[] look, lookFrom, firstLook;
    private final double[] lookAt, lookLen, ahead, behind;
    public final String[] comes;
    private final String[] goes;
    private double now = -1e9;
    private int next;

    // the camera: what it follows, and where it was before that
    private String rel = "Player";
    private double relX, relY, oldX, oldY, turned, turnLen;
    private String turnEase = "Linear";

    // the rest of the picture
    public int bgColor, bgTint;
    public String bgImage = "", bgMode = "FitToScreen";
    public double bgSize = 1, bgParX = 1, bgParY = 1;
    public boolean bgLock, mirrors, bloomOn, bgPlain;
    public int bloomColor = 0xFFFFFF;
    /** both flashes, behind [0] and in front [1]: start, length, colours, how strong */
    private final double[][] flash = {{-1e9, 1, 0, 0, 0, 0}, {-1e9, 1, 0, 0, 0, 0}};
    private final String[] flashEase = {"Linear", "Linear"};
    private double shakeAt = -1e9, shakeLen, shakeBy, shakeFast, scrollX, scrollY, scrollVx, scrollVy, scrollAt;
    private boolean shakeFade;

    public static final List<String> FILTERS = List.of("Grayscale", "Sepia", "Invert", "VHS", "EightiesTV", "FiftiesTV", "Arcade", "LED", "Rain", "Blizzard", "PixelSnow", "Compression", "Glitch", "Pixelate", "Waves", "Static", "Grain", "MotionBlur", "Fisheye", "Aberration", "Drawing", "Neon", "Handheld", "NightVision", "Funk", "Tunnel", "Weird3D", "Blur", "BlurFocus", "GaussianBlur", "HexagonBlack", "Posterize", "Sharpen", "Contrast", "EdgeBlackLine", "OilPaint", "SuperDot", "WaterDrop", "LightWater", "Petals", "PetalsInstant");
    public double filter(String name) { int i = FILTERS.indexOf(name); return i < 0 ? 0 : fx.v[i]; }

    /** Something placed in the level: a picture, a text, a tile or a planet. */
    public final class Deco {
        static final int W = 16;
        // where its numbers are: place, pivot, turn, size, how solid, colour, how much it follows the camera, and its shift for that
        public static final int X = 0, Y = 1, PX = 2, PY = 3, R = 4, SX = 5, SY = 6, O = 7, CR = 8, CG = 9, CB = 10, FX = 11, FY = 12, GX = 13, GY = 14;
        final JsonObject a;
        final int at;
        public final int floor;
        public final String kind;
        final String[] tags;
        public String image = "", text = "", rel = "Tile";
        public double depth, tileX = 1, tileY = 1;
        public boolean shown, still, same, smooth;
        Deco(JsonObject a, int i) { this.a = a; at = i * W; floor = Math.max(0, Math.min(n - 1, (int) num(a, "floor", 0))); kind = str(a, "eventType", "AddDecoration"); tags = str(a, "tag", "").trim().split("\\s+"); }
        public double get(int k) { return dp.v[at + k]; }
        void start() {
            image = str(a, "decorationImage", ""); text = str(a, "decText", ""); rel = str(a, "relativeTo", a.has("floor") ? "Tile" : "Global");
            depth = num(a, "depth", -1); shown = yes(a, "visible", true); still = yes(a, "lockRotation", false); same = yes(a, "lockScale", false); smooth = yes(a, "imageSmoothing", true);
            tileX = Math.max(1, two(a, "tile", 0, 1)); tileY = Math.max(1, two(a, "tile", 1, 1));
            String c = str(a, "color", "ffffff");
            int q = color(kind.equals("AddObject") ? str(a, str(a, "objectType", "Floor").equals("Floor") ? "trackColor" : "planetColor", c) : c, 0xFFFFFF);
            double[] v = {two(a, "position", 0, 0), two(a, "position", 1, 0), two(a, "pivotOffset", 0, 0), two(a, "pivotOffset", 1, 0), num(a, "rotation", 0), two(a, "scale", 0, 100) / 100, two(a, "scale", 1, 100) / 100, num(a, "opacity", 100) / 100 * alpha(c), q >> 16 & 255, q >> 8 & 255, q & 255, two(a, "parallax", 0, 0) / 100, two(a, "parallax", 1, 0) / 100, two(a, "parallaxOffset", 0, 0), two(a, "parallaxOffset", 1, 0), 0};
            System.arraycopy(v, 0, dp.v, at, W);
        }
        public String object() { return str(a, "objectType", "Floor"); }
        public double objectAngle() { return num(a, "trackAngle", 180); }
        public String objectStyle() { return str(a, "trackStyle", "Standard"); }
    }
    public final List<Deco> decos = new ArrayList<>();
    private final Map<String, List<Deco>> tagged = new HashMap<>();
    private List<Deco> order;
    /** The furthest back first. */
    public List<Deco> sorted() { if (order == null) { order = new ArrayList<>(decos); order.sort(Comparator.comparingDouble((Deco d) -> -d.depth)); } return order; }

    /** Every picture the level uses, by the name it has there. */
    public Set<String> images() {
        Set<String> s = new java.util.LinkedHashSet<>();
        s.add(str(settings, "bgImage", ""));
        for (Deco d : decos) s.add(str(d.a, "decorationImage", ""));
        for (Ev e : events) { if (has(e.a, "bgImage")) s.add(str(e.a, "bgImage", "")); if (has(e.a, "decorationImage")) s.add(str(e.a, "decorationImage", "")); }
        s.removeIf(String::isBlank);
        return s;
    }
    /** What the level wants that can't be shown. */
    public List<String> missing() { List<String> l = new ArrayList<>(); if (!str(settings, "bgVideo", "").isBlank()) l.add("its background video"); return l; }
    public int count() { return events.size(); }

    private void reset() {
        active.clear();
        for (Prop p : props) Arrays.fill(p.by, null);
        System.arraycopy(firstX, 0, tx.v, 0, n); System.arraycopy(firstY, 0, ty.v, 0, n);
        System.arraycopy(baseR, 0, tr.v, 0, n); System.arraycopy(baseS, 0, tsx.v, 0, n); System.arraycopy(baseS, 0, tsy.v, 0, n); System.arraycopy(baseO, 0, to.v, 0, n);
        System.arraycopy(firstLook, 0, look, 0, n);
        Arrays.fill(lookFrom, null);
        rel = str(settings, "relativeTo", "Player");
        relX = relY = 0; turnLen = 0; turned = -1e9;
        cam.v[0] = two(settings, "position", 0, 0); cam.v[1] = two(settings, "position", 1, 0); cam.v[2] = num(settings, "rotation", 0); cam.v[3] = Math.max(1, num(settings, "zoom", 100)) / 100;
        planet.v[0] = planet.v[1] = 1;
        Arrays.fill(fx.v, 0);
        bloom.v[0] = 0; bloom.v[1] = .5; bloomOn = false; mirrors = false;
        tile.v[0] = tile.v[1] = 1;
        scrollX = scrollY = scrollVx = scrollVy = 0; scrollAt = 0;
        shakeAt = flash[0][0] = flash[1][0] = -1e9;
        bgColor = color(str(settings, "backgroundColor", "000000"), 0);
        background(settings);
        for (Deco d : decos) d.start();
        order = null;
        next = 0;
        now = -1e9;
    }
    private void background(JsonObject a) {
        if (has(a, "color")) bgColor = color(str(a, "color", ""), bgColor);
        if (a.has("bgImage")) bgImage = str(a, "bgImage", "");
        bgTint = color(str(a, a.has("imageColor") ? "imageColor" : "bgImageColor", "ffffff"), 0xFFFFFF);
        bgMode = str(a, "bgDisplayMode", "FitToScreen");
        bgSize = Math.max(.01, num(a, "unscaledSize", num(a, "scalingRatio", 100)) / 100);
        bgParX = two(a, "parallax", 0, 100) / 100; bgParY = two(a, "parallax", 1, 100) / 100;
        bgLock = yes(a, "lockRot", false);
    }

    /** Goes to a moment. */
    public void at(double t) {
        if (t < now - 1) reset();
        while (next < events.size() && events.get(next).time <= t) fire(events.get(next++));
        active.removeIf(g -> { if (g.p.by[g.i] != g.w) return true; g.p.v[g.i] = g.w.at(t); if (t >= g.w.start + g.w.len) { g.p.by[g.i] = null; return true; } return false; });
        now = t;
    }
    private void fire(Ev e) {
        JsonObject a = e.a;
        double len = Math.max(0, num(a, "duration", 0)) * e.beat;
        String ease = str(a, "ease", "Linear");
        switch (e.type) {
            case "MoveTrack" -> {
                int from = ref(a.get("startTile"), e.floor, e.floor), till = ref(a.get("endTile"), e.floor, e.floor), step = Math.max(1, (int) num(a, "gapLength", 0) + 1);
                boolean pos = has(a, "positionOffset"), rot = has(a, "rotationOffset"), size = has(a, "scale"), op = has(a, "opacity");
                double dx = pos ? two(a, "positionOffset", 0, Double.NaN) : Double.NaN, dy = pos ? two(a, "positionOffset", 1, Double.NaN) : Double.NaN, r = num(a, "rotationOffset", 0), sx = two(a, "scale", 0, Double.NaN) / 100, sy = two(a, "scale", 1, Double.NaN) / 100, o = num(a, "opacity", 100) / 100;
                for (int i = Math.min(from, till); i <= Math.max(from, till); i += step) {
                    go(tx, i, dx, e, len, ease); go(ty, i, dy, e, len, ease);
                    if (rot) go(tr, i, baseR[i] + r, e, len, ease);
                    if (size) { go(tsx, i, sx, e, len, ease); go(tsy, i, sy, e, len, ease); }
                    if (op) go(to, i, o, e, len, ease);
                }
            }
            case "RecolorTrack" -> {
                int from = ref(a.get("startTile"), e.floor, e.floor), till = ref(a.get("endTile"), e.floor, e.floor), step = Math.max(1, (int) num(a, "gapLength", 0) + 1);
                for (int i = Math.min(from, till); i <= Math.max(from, till); i += step) { lookFrom[i] = len > 0 ? look[i] : null; look[i] = look(a, look[i]); lookAt[i] = e.time; lookLen[i] = len; }
            }
            case "MoveCamera" -> {
                String to = has(a, "relativeTo") ? str(a, "relativeTo", rel) : rel;
                boolean moves = has(a, "position") || has(a, "relativeTo");
                double dx = has(a, "position") ? two(a, "position", 0, Double.NaN) : Double.NaN, dy = has(a, "position") ? two(a, "position", 1, Double.NaN) : Double.NaN;
                if (moves) {
                    if (to.equals("Player") && rel.equals("Player")) { go(cam, 0, dx, e, len, ease); go(cam, 1, dy, e, len, ease); }
                    else {
                        settle(e.time);
                        double[] c = camera(e.time, false);
                        oldX = c[0]; oldY = c[1]; turned = e.time; turnLen = len; turnEase = ease;
                        double keepX = Double.isNaN(dx) ? to.startsWith("LastPosition") || !to.equals(rel) ? 0 : cam.v[0] : dx, keepY = Double.isNaN(dy) ? to.startsWith("LastPosition") || !to.equals(rel) ? 0 : cam.v[1] : dy;
                        switch (to) { case "Tile" -> { relX = x[e.floor]; relY = y[e.floor]; } case "LastPosition", "LastPositionNoRotation" -> { relX = c[0]; relY = c[1]; } case "Global" -> relX = relY = 0; default -> { } }
                        rel = to;
                        cam.by[0] = cam.by[1] = null;
                        cam.v[0] = keepX; cam.v[1] = keepY;
                    }
                }
                if (has(a, "rotation")) go(cam, 2, (to.equals("LastPosition") ? cam.v[2] : 0) + num(a, "rotation", 0), e, len, ease);
                if (has(a, "zoom")) go(cam, 3, Math.max(1, num(a, "zoom", 100)) / 100, e, len, ease);
            }
            case "CustomBackground" -> background(a);
            case "Flash" -> { int k = str(a, "plane", "Background").startsWith("Fore") ? 1 : 0; flash[k] = new double[]{e.time, len, color(str(a, "startColor", str(a, "color", "ffffff")), 0xFFFFFF), num(a, "startOpacity", 100) / 100, color(str(a, "endColor", "ffffff"), 0xFFFFFF), num(a, "endOpacity", 0) / 100}; flashEase[k] = ease; }
            case "SetFilter" -> {
                String f = str(a, "filter", str(a, "filterType", ""));
                if (yes(a, "disableOthers", false)) for (int i = 0; i < FILTERS.size(); i++) if (!FILTERS.get(i).equals(f)) { fx.v[i] = 0; fx.by[i] = null; }
                int i = FILTERS.indexOf(f);
                if (i >= 0) if (!yes(a, "enabled", true)) { fx.v[i] = 0; fx.by[i] = null; } else go(fx, i, num(a, "intensity", 100) / 100, e, len, ease);
            }
            case "HallOfMirrors" -> mirrors = yes(a, "enabled", true);
            case "ShakeScreen" -> { shakeAt = e.time; shakeLen = Math.max(1, len); shakeBy = num(a, "strength", 100) / 100; shakeFast = Math.max(.05, num(a, "intensity", 100) / 100); shakeFade = yes(a, "fadeOut", true); }
            case "Bloom" -> { bloomOn = yes(a, "enabled", true); bloomColor = color(str(a, "color", "ffffff"), 0xFFFFFF); go(bloom, 0, bloomOn ? num(a, "intensity", 100) / 100 : 0, e, len, ease); go(bloom, 1, num(a, "threshold", 50) / 100, e, len, ease); }
            case "ScreenTile" -> { go(tile, 0, Math.max(.1, two(a, "tile", 0, num(a, "tileX", 1))), e, len, ease); go(tile, 1, Math.max(.1, two(a, "tile", 1, num(a, "tileY", 1))), e, len, ease); }
            case "ScreenScroll" -> { double[] s = scroll(e.time); scrollX = s[0]; scrollY = s[1]; scrollAt = e.time; scrollVx = two(a, "scroll", 0, 0) / 100; scrollVy = two(a, "scroll", 1, 0) / 100; if (scrollVx == 0 && scrollVy == 0) scrollX = scrollY = 0; }
            case "ScalePlanets" -> { String w = str(a, "targetPlanet", "Both"); double s = num(a, "scale", 100) / 100; if (!w.startsWith("Ice")) go(planet, 0, s, e, len, ease); if (!w.startsWith("Fire")) go(planet, 1, s, e, len, ease); }
            case "MoveDecorations", "SetObject" -> {
                for (String t : str(a, "tag", "").trim().split("\\s+")) for (Deco d : tagged.getOrDefault(t, List.of())) {
                    if (has(a, "visible")) d.shown = yes(a, "visible", true);
                    if (has(a, "decorationImage")) d.image = str(a, "decorationImage", "");
                    if (has(a, "depth")) { d.depth = num(a, "depth", d.depth); order = null; }
                    if (has(a, "relativeTo")) d.rel = str(a, "relativeTo", d.rel);
                    if (has(a, "positionOffset")) { double q = two(a, "positionOffset", 0, Double.NaN), z = two(a, "positionOffset", 1, Double.NaN); boolean own = has(a, "relativeTo"); go(dp, d.at, (own ? 0 : two(d.a, "position", 0, 0)) + q, e, len, ease); go(dp, d.at + 1, (own ? 0 : two(d.a, "position", 1, 0)) + z, e, len, ease); }
                    if (has(a, "pivotOffset")) { go(dp, d.at + Deco.PX, two(a, "pivotOffset", 0, Double.NaN), e, len, ease); go(dp, d.at + Deco.PY, two(a, "pivotOffset", 1, Double.NaN), e, len, ease); }
                    if (has(a, "rotationOffset")) go(dp, d.at + Deco.R, num(d.a, "rotation", 0) + num(a, "rotationOffset", 0), e, len, ease);
                    if (has(a, "scale")) { go(dp, d.at + Deco.SX, two(a, "scale", 0, Double.NaN) / 100, e, len, ease); go(dp, d.at + Deco.SY, two(a, "scale", 1, Double.NaN) / 100, e, len, ease); }
                    if (has(a, "opacity")) go(dp, d.at + Deco.O, num(a, "opacity", 100) / 100, e, len, ease);
                    if (has(a, "color")) { int c = color(str(a, "color", ""), 0xFFFFFF); go(dp, d.at + Deco.CR, c >> 16 & 255, e, len, ease); go(dp, d.at + Deco.CG, c >> 8 & 255, e, len, ease); go(dp, d.at + Deco.CB, c & 255, e, len, ease); }
                    if (has(a, "parallax")) { go(dp, d.at + Deco.FX, two(a, "parallax", 0, Double.NaN) / 100, e, len, ease); go(dp, d.at + Deco.FY, two(a, "parallax", 1, Double.NaN) / 100, e, len, ease); }
                    if (has(a, "parallaxOffset")) { go(dp, d.at + Deco.GX, two(a, "parallaxOffset", 0, Double.NaN), e, len, ease); go(dp, d.at + Deco.GY, two(a, "parallaxOffset", 1, Double.NaN), e, len, ease); }
                }
            }
            case "SetText" -> { for (String t : str(a, "tag", "").trim().split("\\s+")) for (Deco d : tagged.getOrDefault(t, List.of())) d.text = str(a, "decText", ""); }
            default -> { }
        }
    }
    /** Brings everything that's moving to a moment, for events that need to know where things are. */
    private void settle(double t) { for (Going g : active) if (g.p.by[g.i] == g.w) g.p.v[g.i] = g.w.at(t); }

    // ---------------------------------------------------------------- what it looks like now

    public double now() { return now; }
    /** The tile the planets stand on. */
    public int on(double t) { int a = 0, b = n; while (a < b) { int m = (a + b) >>> 1; if (time[m] <= t) a = m + 1; else b = m; } return Math.max(0, a - 1); }
    public double tileX(int i) { return x[i] + tx.v[i]; }
    public double tileY(int i) { return y[i] + ty.v[i]; }
    public double tileTurn(int i) { return tr.v[i]; }
    public double tileW(int i) { return tsx.v[i]; }
    public double tileH(int i) { return tsy.v[i]; }

    /** Where the planet in the air is, as an angle. */
    public double angle(double t) {
        int i = on(t);
        double in = i == 0 ? 180 : mid[i - 1] ? exit[i - 1] + 180 : exit[i - 1] + 180;
        double len = i + 1 < n ? time[i + 1] - time[i] : 60000 / bpm[i] * 2;
        return in + lead[i] + (len <= 0 ? 0 : turn[i] * (t - time[i]) / len);
    }
    public double planetSize(int k) { return planet.v[k]; }

    private double[] player(double t) {
        // it hurries after the planets, a little behind
        int i = on(t), a = Math.max(0, i - 8);
        double cx = tileX(a), cy = tileY(a);
        for (int k = a + 1; k <= i; k++) { double f = 1 - Math.exp(-((k == i ? t : time[k + 1]) - time[k]) / Math.max(90, 60000 / bpm[k] * .55)); cx += (tileX(k) - cx) * f; cy += (tileY(k) - cy) * f; }
        return new double[]{cx, cy};
    }
    /** The middle of the picture, how far it's turned, and how far out it's zoomed (1 = normal). */
    public double[] camera(double t) { return camera(t, true); }
    private double[] camera(double t, boolean shaken) {
        double tx, ty;
        if (rel.equals("Player")) { double[] p = player(t); tx = p[0] + cam.v[0]; ty = p[1] + cam.v[1]; } else { tx = relX + cam.v[0]; ty = relY + cam.v[1]; }
        if (t < turned + turnLen) { double f = Ease.at(turnEase, (t - turned) / turnLen); tx = oldX + (tx - oldX) * f; ty = oldY + (ty - oldY) * f; }
        if (shaken && t >= shakeAt && t < shakeAt + shakeLen) { double k = shakeBy * .22 * (shakeFade ? 1 - (t - shakeAt) / shakeLen : 1), w = t / 1000 * 42 * shakeFast; tx += k * (Math.sin(w * 1.9) + Math.sin(w * 3.1 + 1)) / 2; ty += k * (Math.cos(w * 2.3) + Math.sin(w * 2.7 + 2)) / 2; }
        return new double[]{tx, ty, cam.v[2], cam.v[3]};
    }
    /** A flash's colour and strength, or null. plane: 0 = behind the tiles, 1 = over everything */
    public double[] flash(int plane, double t) {
        double[] f = flash[plane];
        if (t < f[0]) return null;
        double k = f[1] <= 0 ? 1 : Ease.at(flashEase[plane], (t - f[0]) / f[1]), a = f[3] + (f[5] - f[3]) * k;
        return a <= .003 ? null : new double[]{mix((int) f[2], (int) f[4], k), a};
    }
    public double bloom() { return bloomOn || bloom.v[0] > 0 ? bloom.v[0] : 0; }
    public double threshold() { return bloom.v[1]; }
    public double[] tiling() { return tile.v; }
    public double[] scroll(double t) { return new double[]{scrollX + scrollVx * (t - scrollAt) / 1000, scrollY + scrollVy * (t - scrollAt) / 1000}; }

    public static int mix(int a, int b, double f) { int o = 0; f = Math.max(0, Math.min(1, f)); for (int s = 0; s < 24; s += 8) o |= (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * f) << s; return o; }
    private int paint(Look l, int i, double t) {
        double p = t / 1000 / l.sec - l.pulse * i / l.length;
        p -= Math.floor(p);
        return switch (l.type) {
            case "Stripes" -> i % 2 == 0 ? l.a : l.b;
            case "Glow" -> mix(l.a, l.b, .5 - .5 * Math.cos(p * Math.PI * 2));
            case "Blink" -> mix(l.a, l.b, p);
            case "Switch" -> p < .5 ? l.a : l.b;
            case "Rainbow" -> hue(p);
            case "Volume" -> { int k = on(t); double beat = 60000 / bpm[k], f = ((t - time[k]) / beat) % 1; yield mix(l.b, l.a, Math.exp(-Math.max(0, f) * 3)); }
            default -> l.a;
        };
    }
    static int hue(double h) { int o = 0; for (int k = 0; k < 3; k++) { double v = Math.abs(((h * 6 + (k == 0 ? 0 : k == 1 ? 4 : 2)) % 6) - 3) - 1; o = o << 8 | (int) (255 * (.32 + .68 * Math.max(0, Math.min(1, v)))); } return o; }
    public int tileColor(int i, double t) { int c = paint(look[i], i, t); return lookFrom[i] != null && t < lookAt[i] + lookLen[i] ? mix(paint(lookFrom[i], i, t), c, (t - lookAt[i]) / lookLen[i]) : c; }
    public String tileStyle(int i) { return look[i].style; }

    /** How a tile comes and goes: shift x, shift y, turn, size, how solid. Null = not there. */
    public double[] coming(int i, double t) {
        double solid = to.v[i];
        if (solid <= .003) return null;
        double beat = 60000 / bpm[Math.min(i, n - 1)], f = 1;
        String how = "None";
        boolean leaving = false;
        if (!comes[i].equals("None") && i > 0) { double from = time[i] - ahead[i] * beat; if (t < from) return null; f = Math.min(1, (t - from) / Math.min(ahead[i] * beat * .5 + 1, 500)); if (f < 1) how = comes[i]; }
        if (!goes[i].equals("None")) { double from = (i + 1 < n ? time[i + 1] : time[i]) + behind[i] * beat; if (t > from) { f = 1 - (t - from) / 500; how = goes[i]; leaving = true; if (f <= 0) return null; } }
        double[] o = {0, 0, 0, 1, solid};
        if (how.equals("None")) return o;
        double k = Ease.at("OutCubic", f), away = 1 - k, r = i * 2.399963;
        if (how.startsWith("Assemble") || how.startsWith("Scatter")) { double d = how.endsWith("Far") ? 9 : 2.5; o[0] = Math.cos(r) * d * away; o[1] = Math.sin(r) * d * away; o[2] = away * 200 * Math.sin(r * 3); o[4] *= k; }
        else if (how.equals("Extend") || how.equals("Retract")) { int j = leaving ? Math.min(n - 1, i + 1) : Math.max(0, i - 1); o[0] = (x[j] - x[i]) * away; o[1] = (y[j] - y[i]) * away; o[4] *= Math.min(1, f * 3); }
        else if (how.startsWith("Grow") || how.startsWith("Shrink")) { o[3] = k; if (how.endsWith("Spin")) o[2] = away * 180; }
        else if (how.equals("Drop")) { o[1] = away * 4; o[4] *= k; }
        else if (how.equals("Rise")) { o[1] = -away * 4; o[4] *= k; }
        else o[4] *= k;
        return o;
    }
}
