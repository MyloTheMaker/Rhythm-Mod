package dev.rhythmmod.song;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.function.DoublePredicate;
import java.util.function.DoubleUnaryOperator;

/**
 * Making levels like the ones of A Dance of Fire and Ice: from the notes of a song, or tile by tile with undo. How far the path turns at a
 * tile is how long it lasts: straight on is a beat, a left turn half a beat. The track editor's screen sits on top of this, and so do the
 * levels of the songs that come with the mod.
 */
public final class Track {
    public JsonObject level;
    public Level now;
    public boolean dirty;
    private final Deque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();

    public Track(JsonObject level) { this.level = level.deepCopy(); even(); now = new Level(this.level); }

    // ---------------------------------------------------------------- from notes

    /** How a path should be laid. speed = times the song's tempo from a moment on, three = with three planets, hop = with a midspin after this one */
    public record Plan(DoubleUnaryOperator speed, DoublePredicate three, DoublePredicate hop) { public static final Plan PLAIN = new Plan(t -> 1, t -> false, t -> false); }

    /** The moments somebody has to press at, each once. */
    public static List<double[]> beats(Part p) {
        List<double[]> l = new ArrayList<>();
        for (Note n : p.notes) { if (n.kind().avoid()) continue; if (!l.isEmpty() && n.time() - l.get(l.size() - 1)[0] < 35) { double[] q = l.get(l.size() - 1); q[1] = Math.max(q[1], n.length()); } else l.add(new double[]{n.time(), n.length()}); }
        return l;
    }

    private static final class Way {
        final Way before; final double x, y, dir, cost; final boolean cw, twirl;
        Way(Way b, double x, double y, double dir, double cost, boolean cw, boolean twirl) { before = b; this.x = x; this.y = y; this.dir = dir; this.cost = cost; this.cw = cw; this.twirl = twirl; }
    }

    /** A path on which a planet lands at all of these moments (time, how long it's held). It twirls where it would run into itself. */
    public static JsonObject lay(Song s, List<double[]> at, Plan plan) {
        int n = at.size();
        double[] bpm = new double[n];
        for (int i = 0; i < n; i++) bpm[i] = s.bpmAt(at.get(i)[0] + 1) * plan.speed.applyAsDouble(at.get(i)[0]);
        JsonObject o = new JsonObject(), set = new JsonObject();
        JsonArray ang = new JsonArray(), acts = new JsonArray();
        double base = n == 0 ? s.bpmAt(0) : bpm[0];
        set.addProperty("version", 13); set.addProperty("song", s.title); set.addProperty("artist", s.artist); set.addProperty("bpm", base); set.addProperty("offset", n == 0 ? s.timing.get(0)[0] : at.get(0)[0]); set.addProperty("pitch", 100);
        for (String[] k : new String[][]{{"trackColorType", "Single"}, {"trackColor", "debb7b"}, {"secondaryTrackColor", "ffffff"}, {"trackColorPulse", "None"}, {"trackStyle", "Standard"}, {"trackAnimation", "Fade"}, {"trackDisappearAnimation", "Fade"}, {"backgroundColor", "101121"}, {"relativeTo", "Player"}}) set.addProperty(k[0], k[1]);
        set.addProperty("beatsAhead", 8); set.addProperty("beatsBehind", 4); set.addProperty("zoom", 150);
        set.add("position", pair(0, 0));
        // how far each tile turns, and what has to be waited out on top
        double[] go = new double[n], wait = new double[n]; int[] hold = new int[n];
        boolean[] hop = new boolean[n], three = new boolean[n];
        for (int i = 0; i + 1 < n; i++) {
            double g = (at.get(i + 1)[0] - at.get(i)[0]) * bpm[i] / 60000;
            double r = Math.rint(g * 48) / 48;
            if (Math.abs(g - r) < .004) g = r;
            three[i] = plan.three.test(at.get(i)[0]);
            if (g > 2 && at.get(i)[1] > (at.get(i + 1)[0] - at.get(i)[0]) * .6) { hold[i] = (int) Math.floor((g - .5) / 2); g -= hold[i] * 2; }
            if (g > 1.55) { double k = three[i] ? 2 / 3.0 : 1; wait[i] = g - k; g = k; }
            hop[i] = g < 1.5 && plan.hop.test(at.get(i)[0]);
            go[i] = g * 180;
        }
        // the way: keep a few dozen of the best ones going
        List<Way> all = List.of(new Way(null, 1, 0, 0, 0, true, false));
        for (int i = 0; i + 1 < n; i++) {
            List<Way> next = new ArrayList<>();
            for (Way w : all) for (int k = 0; k < 2; k++) {
                boolean cw = w.cw ^ k == 1;
                double from = w.dir, x = w.x, y = w.y;
                if (hop[i]) { from += 180; x += Math.cos(Math.toRadians(from)); y += Math.sin(Math.toRadians(from)); }
                double turn = go[i] + (three[i] && !hop[i] ? 60 : 0), dir = turnOf(from + 180 + (cw ? -turn : turn)), nx = x + Math.cos(Math.toRadians(dir)), ny = y + Math.sin(Math.toRadians(dir));
                double wish = 32 * Math.sin(i / 23.0), c = w.cost + (k == 1 ? .22 : 0) + .16 * (1 - Math.cos(Math.toRadians(dir - wish))) + Math.max(0, Math.abs(ny) - 7) * .05;
                int far = 0;
                for (Way q = w.before; q != null && far < 46; q = q.before, far++) { double d = Math.hypot(q.x - nx, q.y - ny); if (d < (far == 0 ? .5 : .98)) c += far == 0 ? .6 : 2.2 + (1 - d) * 2; }
                next.add(new Way(w, nx, ny, dir, c, cw, k == 1));
            }
            next.sort(java.util.Comparator.comparingDouble(w -> w.cost));
            List<Way> best = new ArrayList<>();
            for (Way w : next) { boolean same = false; for (Way q : best) if (Math.abs(q.x - w.x) < .01 && Math.abs(q.y - w.y) < .01 && q.cw == w.cw && Math.abs(q.dir - w.dir) < .01) { same = true; break; } if (!same) best.add(w); if (best.size() >= 36) break; }
            all = best;
        }
        List<Way> path = new ArrayList<>();
        for (Way w = all.get(0); w != null; w = w.before) path.add(w);
        Collections.reverse(path);
        // written down, and counted along: what rounding leaves over goes into the next tile
        ang.add(0);
        double was = base;
        boolean tri = false, cw = true;
        double dir = 0;
        for (int i = 0; i + 1 < n; i++) {
            int f = ang.size();
            boolean twirl = path.get(i + 1).twirl;
            if (Math.abs(bpm[i] - was) > 1e-6) { JsonObject a = event(f, "SetSpeed"); a.addProperty("speedType", "Bpm"); a.addProperty("beatsPerMinute", bpm[i]); a.addProperty("bpmMultiplier", 1); acts.add(a); was = bpm[i]; }
            if (three[i] != tri) { JsonObject a = event(f, "MultiPlanet"); a.addProperty("planets", three[i] ? "ThreePlanets" : "TwoPlanets"); acts.add(a); tri = three[i]; }
            if (twirl) { acts.add(event(f, "Twirl")); cw = !cw; }
            if (hop[i]) { ang.add(999); dir = turnOf(dir + 180); f++; }
            if (hold[i] > 0) { JsonObject a = event(f, "Hold"); a.addProperty("duration", hold[i]); acts.add(a); }
            if (wait[i] > 0) { JsonObject a = event(f, "Pause"); a.addProperty("duration", wait[i]); acts.add(a); }
            double turn = go[i] + (three[i] && !hop[i] ? 60 : 0);
            dir = turnOf(dir + 180 + (cw ? -turn : turn));
            ang.add(Math.rint(dir * 1e7) / 1e7);
        }
        o.add("angleData", ang); o.add("settings", set); o.add("actions", acts); o.add("decorations", new JsonArray());
        return o;
    }
    private static double turnOf(double a) { return ((a % 360) + 360) % 360; }
    private static JsonArray pair(double a, double b) { JsonArray p = new JsonArray(); p.add(a); p.add(b); return p; }
    public static JsonObject event(int floor, String type) { JsonObject a = new JsonObject(); a.addProperty("floor", floor); a.addProperty("eventType", type); return a; }

    // ---------------------------------------------------------------- back to notes

    /** The notes of a level: one for each tile that has to be pressed. */
    public static Part notes(Level l, String id, String name, String instrument) {
        Part all = new Part(id, name, instrument);
        int[] last = {-1, -1};
        for (int i = 1; i < l.n; i++) {
            if (l.time[i] <= l.time[i - 1] && i > 1) continue; // the hop of a midspin isn't pressed
            if (l.auto[i]) continue;
            // the way the path goes picks the lane, but never the same one twice in a hurry
            int way = (int) Math.round((((l.exit[i] % 360) + 360) % 360) / 90) % 4, lane = new int[]{3, 2, 0, 1}[way];
            if (l.time[i] - l.time[i - 1] < 260) for (int k = 0; k < 4 && (lane == last[0] || l.time[i] - l.time[i - 1] < 110 && lane == last[1]); k++) lane = (lane + 1) % 4;
            last[1] = last[0];
            last[0] = lane;
            all.notes.add(new Note(l.time[i], lane, l.hold[i], -1));
        }
        return all;
    }
    public static void tempo(Level l, List<double[]> timing) {
        timing.add(new double[]{l.time[1], l.bpm[0]});
        double was = l.bpm[0];
        for (int i = 1; i < l.n; i++) if (l.bpm[i] != was) timing.add(new double[]{l.time[i], was = l.bpm[i]});
    }

    // ---------------------------------------------------------------- tile by tile

    /** Older levels write their path in letters. */
    private void even() {
        JsonArray a = new JsonArray();
        for (double d : Level.angles(level)) a.add(d);
        level.add("angleData", a);
        level.remove("pathData");
        for (String k : new String[]{"actions", "decorations"}) if (!level.has(k) || !level.get(k).isJsonArray()) level.add(k, new JsonArray());
        if (!level.has("settings") || !level.get("settings").isJsonObject()) level.add("settings", new JsonObject());
    }
    private JsonArray ang() { return level.getAsJsonArray("angleData"); }
    public JsonArray actions() { return level.getAsJsonArray("actions"); }
    public JsonObject settings() { return level.getAsJsonObject("settings"); }
    private void mark() { undo.push(level.toString()); while (undo.size() > 120) undo.removeLast(); redo.clear(); }
    private void done() { now = new Level(level); dirty = true; }
    private boolean back(Deque<String> from, Deque<String> to) { if (from.isEmpty()) return false; to.push(level.toString()); level = JsonParser.parseString(from.pop()).getAsJsonObject(); done(); return true; }
    public boolean undo() { return back(undo, redo); }
    public boolean redo() { return back(redo, undo); }
    private static int floor(JsonElement e) { try { return e.getAsJsonObject().get("floor").getAsInt(); } catch (RuntimeException x) { return -1; } }
    private void shift(int after, int by) { for (String k : new String[]{"actions", "decorations"}) for (JsonElement e : level.getAsJsonArray(k)) { int f = floor(e); if (f > after) e.getAsJsonObject().addProperty("floor", f + by); } }
    private double way(int i) { double[] d = Level.angles(level); return i <= 0 ? 0 : d[i - 1] == 999 ? now.exit[i - 1] : d[i - 1]; }

    /** A new tile behind this one, in a direction (or 999: a midspin on this one). Gives back which one it is. */
    public int add(int i, double way) {
        mark();
        i = Math.max(0, Math.min(now.n - 1, i));
        List<JsonElement> l = new ArrayList<>(ang().asList());
        l.add(i, new com.google.gson.JsonPrimitive(way));
        JsonArray a = new JsonArray(); l.forEach(a::add);
        level.add("angleData", a);
        shift(i, 1);
        done();
        return i + 1;
    }
    /** So that this tile lasts so many beats: the path goes on the way it has to, on the side the planets turn. */
    public int addBeats(int i, double beats) {
        double turn = beats * 180 + (three(i) ? 60 : 0), came = way(i) + 180;
        return add(i, Math.rint(turnOf(came + (now.cw[i] ? -turn : turn)) * 1e7) / 1e7);
    }
    private boolean three(int i) { boolean t = false; for (JsonElement e : actions()) if (floor(e) <= i && e.getAsJsonObject().get("eventType").getAsString().equals("MultiPlanet")) t = e.getAsJsonObject().get("planets").getAsString().startsWith("Three"); return t; }
    public int remove(int i) {
        if (i <= 0 || now.n <= 3) return i;
        mark();
        ang().remove(i - 1);
        for (String k : new String[]{"actions", "decorations"}) { JsonArray keep = new JsonArray(); for (JsonElement e : level.getAsJsonArray(k)) if (floor(e) != i) keep.add(e); level.add(k, keep); }
        shift(i, -1);
        done();
        return Math.min(i, now.n - 1);
    }
    /** Turns everything behind a tile, so that only this tile's length changes. */
    public void swing(int i, double by) {
        if (i < 0 || i >= now.n - 1) return;
        mark();
        double[] d = Level.angles(level);
        JsonArray a = new JsonArray();
        for (int k = 0; k < d.length; k++) a.add(k >= i && d[k] != 999 ? Math.rint(turnOf(d[k] + by) * 1e7) / 1e7 : d[k]);
        level.add("angleData", a);
        done();
    }
    public List<JsonObject> events(int i) { List<JsonObject> l = new ArrayList<>(); for (JsonElement e : actions()) if (floor(e) == i) l.add(e.getAsJsonObject()); return l; }
    public JsonObject has(int i, String type) { for (JsonObject o : events(i)) if (o.get("eventType").getAsString().equals(type)) return o; return null; }
    public void put(JsonObject e) { mark(); actions().add(e); done(); }
    public void drop(JsonObject e) { mark(); JsonArray keep = new JsonArray(); boolean gone = false; for (JsonElement x : actions()) if (!gone && x.equals(e)) gone = true; else keep.add(x); level.add("actions", keep); done(); }
    /** On or off: Twirl, Checkpoint. Everything behind a twirl is mirrored, so that nothing gets longer or shorter. */
    public void toggle(int i, String type) {
        JsonObject o = has(i, type);
        if (!type.equals("Twirl")) { if (o != null) drop(o); else put(event(i, type)); return; }
        if (i <= 0 || i >= now.n - 1) return;
        double from = way(i);
        if (o != null) drop(o); else put(event(i, type));
        double[] d = Level.angles(level);
        JsonArray a = new JsonArray();
        for (int k = 0; k < d.length; k++) a.add(k >= i && d[k] != 999 ? Math.rint(turnOf(2 * from - d[k]) * 1e7) / 1e7 : d[k]);
        level.add("angleData", a);
        done();
    }
    public void set(String key, JsonElement v) { mark(); settings().add(key, v); done(); }
    /** All of the path anew, for other moments. Flashes, cameras and the like move to the tile nearest to where they were; speeds and twirls come from the new path. */
    public void again(Song s, List<double[]> at) {
        mark();
        Level was = now;
        JsonObject o = lay(s, at, Plan.PLAIN), old = level;
        level = o;
        JsonObject set = old.getAsJsonObject("settings");
        for (String k : new String[]{"bpm", "offset"}) set.add(k, o.getAsJsonObject("settings").get(k));
        level.add("settings", set);
        Level l = new Level(level);
        for (String k : new String[]{"actions", "decorations"}) for (JsonElement e : old.getAsJsonArray(k)) {
            JsonObject a = e.getAsJsonObject();
            if (a.get("eventType").getAsString().matches("Twirl|SetSpeed|Pause|Hold|MultiPlanet|FreeRoam|PositionTrack|ScaleRadius")) continue;
            int f = floor(a);
            a.addProperty("floor", f <= 0 ? 0 : near(l, was.time[Math.min(was.n - 1, f)]));
            level.getAsJsonArray(k).add(a);
        }
        done();
    }
    /** The tile that comes nearest to a moment. */
    public static int near(Level l, double t) { int i = Math.max(1, l.on(t)); while (i > 1 && l.time[i - 1] == l.time[i]) i--; return i + 1 < l.n && Math.abs(l.time[i + 1] - t) < Math.abs(l.time[i] - t) ? i + 1 : i; }
}
