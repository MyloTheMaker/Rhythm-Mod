package dev.rhythmmod.song;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Changes to a song for people who know it too well. All of them give the same result every time for the same song. */
public final class Twists {
    /** id: name, what it does. The first ones change the notes, so they only work alone. */
    public static final Map<String, String[]> ALL = new LinkedHashMap<>();
    static {
        ALL.put("two", new String[]{"Two buttons", "Left and right are all there is"});
        ALL.put("mirror", new String[]{"Mirror", "Left and right change places"});
        ALL.put("shuffle", new String[]{"Shuffle", "Every lane goes somewhere else"});
        ALL.put("mines", new String[]{"Minefield", "Mines between the notes. Don't touch them"});
        ALL.put("special", new String[]{"Special notes", "Gold, healing, boomerang, ghost and lane-changing notes all over the song"});
        ALL.put("backwards", new String[]{"Backwards", "The whole song from the end to the start, music included"});
        ALL.put("party", new String[]{"Surprise show", "Transformations, flips, spins and overlays on the beat, for songs that have none"});
        ALL.put("hidden", new String[]{"Hidden", "Notes fade before they arrive"});
        ALL.put("sudden", new String[]{"Sudden", "Notes only show up at the last moment"});
        ALL.put("wobble", new String[]{"Wobble", "Everything sways about"});
        ALL.put("flip", new String[]{"Upside down", "Notes come from the other side (Arrows and Dance Pad), the rest leans over"});
        ALL.put("dark", new String[]{"Lights out", "You only see a circle of light"});
        ALL.put("power", new String[]{"Power cut", "The light runs on you: it gets dark when you stop hitting notes"});
    }
    public static final Set<String> ALONE = Set.of("two", "rails", "mirror", "shuffle", "mines", "special", "backwards");

    /** A changed copy, or the same song when there's nothing to change. */
    public static Song apply(Song s, Set<String> on, boolean alone) {
        boolean notes = alone && on.stream().anyMatch(ALONE::contains), party = on.contains("party");
        if (!notes && !party) return s;
        Song o = Song.fromJson(s.toJson().toString());
        o.id = s.id;
        long seed = s.title.hashCode() * 31L + (long) s.length;
        if (alone && on.contains("backwards")) backwards(o);
        if (notes) for (Map.Entry<String, Chart> c : o.charts.entrySet()) for (Part p : c.getValue().parts.values()) {
            if (on.contains("rails")) Rails.one(p, Rails.gap(c.getKey())); else if (on.contains("two")) two(p);
            Random r = new Random(seed + p.id.hashCode() + c.getKey().hashCode());
            if (on.contains("mirror")) p.notes.replaceAll(n -> n.in(p.lanes - 1 - n.lane()));
            if (on.contains("shuffle")) { List<Integer> l = new ArrayList<>(); for (int i = 0; i < p.lanes; i++) l.add(i); do Collections.shuffle(l, r); while (p.lanes > 1 && inOrder(l)); p.notes.replaceAll(n -> n.in(l.get(n.lane()))); }
            if (on.contains("special")) special(p, r, 7);
            if (on.contains("mines")) mines(o, p, r, 0, o.length, .3);
            p.tidy();
        }
        if (party) party(o, new Random(seed));
        o.tidy();
        return o;
    }
    private static boolean inOrder(List<Integer> l) { for (int i = 0; i < l.size(); i++) if (l.get(i) != i) return false; return true; }

    /**
     * The same tune for two buttons. The left half of the lanes goes left, the right half goes right, and what's in the middle takes turns.
     * Quick runs go back and forth between the hands, and a held note stops when its button is needed again.
     */
    public static void two(Part p) {
        if (p.lanes <= 2) return;
        p.notes.sort(java.util.Comparator.comparingDouble(Note::time).thenComparingInt(Note::lane));
        List<Note> out = new ArrayList<>();
        int[] last = {-1, -1};
        int hand = 1, was = -1;
        double at = -1e9;
        for (Note n : p.notes) {
            int side = n.lane() * 2 + 1 == p.lanes ? 1 - hand : n.lane() * 2 >= p.lanes ? 1 : 0;
            double gap = n.time() - at;
            boolean avoid = n.kind().avoid();
            if (!avoid && gap >= 35 && gap < 190 && side == hand && n.lane() != was) side = 1 - hand;
            int k = last[side];
            if (k >= 0) {
                Note q = out.get(k);
                if (n.time() - q.time() < 35) { if (!avoid && (q.kind().avoid() || n.length() > q.length())) out.set(k, new Note(q.time(), side, n.length(), n.pitch(), q.kind().avoid() ? n.kind() : q.kind())); continue; }
                if (q.end() > n.time() - 70) { if (avoid) continue; double len = n.time() - 70 - q.time(); out.set(k, new Note(q.time(), side, len < 120 ? 0 : len, q.pitch(), q.kind())); }
            }
            last[side] = out.size();
            out.add(n.in(side));
            if (avoid) continue;
            hand = side; was = n.lane(); at = n.time();
        }
        p.notes.clear();
        p.notes.addAll(out);
        p.lanes = 2;
        p.tidy();
    }

    /** Turns about one in so many notes into something else. */
    public static void special(Part p, Random r, int every) { special(p, r, every, Kind.GOLD, Kind.BACK, Kind.HEAL, Kind.GHOST, Kind.SWAP, Kind.GOLD, Kind.MUST); }
    public static void special(Part p, Random r, int every, Kind... k) {
        int next = k.length > 3 ? 3 + r.nextInt(every) : 1;
        for (int i = 0; i < p.notes.size(); i++) { if (i < next || p.notes.get(i).kind() != Kind.NORMAL) continue; p.notes.set(i, p.notes.get(i).as(k[r.nextInt(k.length)])); next = i + 1 + every / 2 + r.nextInt(every); }
    }
    /** Mines halfway between beats, in lanes nobody needs just then. chance = how many of the free spots get one */
    public static void mines(Song s, Part p, Random r, double from, double to, double chance) {
        List<Note> add = new ArrayList<>();
        double beat = Math.ceil(s.beatAt(from)), end = Math.min(s.beatAt(to), beat + 5000);
        double ms = from;
        for (; beat < end; beat += 1) {
            ms = time(s, beat + .5);
            if (r.nextDouble() > chance) continue;
            int lane = r.nextInt(p.lanes);
            boolean busy = false;
            for (Note n : p.notes) { if (n.time() > ms + 260) break; if (n.lane() == lane && n.end() > ms - 260) { busy = true; break; } }
            if (!busy) add.add(new Note(ms, lane, 0, -1, Kind.MINE));
        }
        p.notes.addAll(add);
        p.tidy();
    }
    /** When a beat is. */
    static double time(Song s, double beat) { double t = beat * 500; for (int i = 0; i < 40; i++) { double off = beat - s.beatAt(t); if (Math.abs(off) < 1e-6) break; t += off * 60000 / s.bpmAt(t); } return t; }

    private static void backwards(Song o) {
        double end = o.length;
        for (Chart c : o.charts.values()) for (Part p : c.parts.values()) p.notes.replaceAll(n -> n.at(end - n.end()));
        for (SynthTrack t : o.synth) for (double[] n : t.notes) n[0] = end - n[0] - n[1];
        // each tempo now starts where it used to stop
        List<double[]> t = new ArrayList<>();
        for (int i = o.timing.size() - 1; i >= 0; i--) { double stop = i + 1 < o.timing.size() ? o.timing.get(i + 1)[0] : end; t.add(new double[]{end - stop, o.timing.get(i)[1]}); }
        o.timing.clear();
        o.timing.addAll(t);
        o.lyrics.clear();
        o.focus.clear();
        o.cues.replaceAll(c -> c.at(Math.max(0, end - c.time())));
    }

    /** A show for songs that don't bring one: something new every eight bars or so. */
    public static void party(Song s, Random r) {
        if (s.cues.stream().filter(c -> !c.type().equals("section") && !c.type().equals("kiai")).count() > 6) return;
        List<String> parts = new ArrayList<>(s.charts.values().iterator().next().parts.keySet());
        String[] names = {"Star Form", "Shadow Form", "Fire Form", "Ice Form", "Glitch Form", "Golden Form"};
        double first = Math.ceil(s.beatAt(0) / 16) * 16 + 16;
        int k = r.nextInt(6);
        for (double b = first; time(s, b) < s.length - 6000 && b < first + 4000; b += 32, k++) {
            double t = time(s, b), bar = time(s, b + 4) - t;
            switch (k % 6) {
                case 0 -> { for (String p : parts) s.cues.add(new Cue(t, "singer", p, names[r.nextInt(names.length)], 0, 0)); s.cues.add(new Cue(t, "flash", "", "FFFFFF", .6, 0)); s.cues.add(new Cue(t, "shake", .5, .4)); }
                case 1 -> { s.cues.add(new Cue(t, "flip", 1, 0)); s.cues.add(new Cue(t + bar * 4, "flip", 0, 0)); }
                case 2 -> { s.cues.add(new Cue(t, "overlay", "", new String[]{"rain", "snow", "stars", "glow"}[r.nextInt(4)], bar * 6 / 1000, .8)); s.cues.add(new Cue(t, "kiai", 1, 0)); s.cues.add(new Cue(t + bar * 6, "kiai", 0, 0)); }
                case 3 -> { s.cues.add(new Cue(t, "spin", 1, bar / 1000)); s.cues.add(new Cue(t + bar * 2, "spin", -1, bar / 1000)); }
                case 4 -> { s.cues.add(new Cue(t, "speed", 1.4, 1)); s.cues.add(new Cue(t + bar * 4, "speed", .8, 1)); s.cues.add(new Cue(t + bar * 7, "speed", 1, 1)); }
                default -> { s.cues.add(new Cue(t, "wobble", 1, 0)); s.cues.add(new Cue(t, "overlay", "", "glitch", bar * 3 / 1000, .6)); s.cues.add(new Cue(t + bar * 5, "wobble", 0, 0)); }
            }
        }
        for (String p : parts) s.cues.add(new Cue(Math.max(0, s.length - 4000), "singer", p, "", 0, 0));
    }
    private Twists() {}
}
