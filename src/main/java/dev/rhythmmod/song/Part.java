package dev.rhythmmod.song;

import java.util.ArrayList;
import java.util.List;

/** What one player plays: the singer, the opponent, the drums... */
public final class Part {
    public final String id;
    public String name;
    public String instrument;
    public int lanes = 4;
    public final List<Note> notes = new ArrayList<>();

    public Part(String id, String name, String instrument) { this.id = id; this.name = name; this.instrument = instrument; }
    public Part lanes(int n) { lanes = n; return this; }

    /** Sorts, drops doubles, keeps every note inside the lanes, and folds lane counts nobody has fingers for. */
    public void tidy() {
        int from = Math.max(1, lanes), to = from == 2 ? 2 : Math.max(4, Math.min(9, from)); // two buttons are a way to play of their own
        notes.sort(java.util.Comparator.comparingDouble(Note::time).thenComparingInt(Note::lane));
        List<Note> out = new ArrayList<>();
        double[] last = new double[to], end = new double[to];
        java.util.Arrays.fill(last, -1e9);
        java.util.Arrays.fill(end, -1e9);
        // where a mine and a note are in the same place, the note counts
        if (notes.stream().anyMatch(n -> n.kind().avoid())) {
            java.util.Map<Integer, java.util.TreeMap<Double, Double>> real = new java.util.HashMap<>();
            for (Note n : notes) if (!n.kind().avoid()) real.computeIfAbsent(n.lane(), k -> new java.util.TreeMap<>()).merge(n.time(), n.end(), Math::max);
            notes.removeIf(n -> { if (!n.kind().avoid() || !real.containsKey(n.lane())) return false; var m = real.get(n.lane()); var a = m.floorEntry(n.time() + 60); return a != null && (n.time() - a.getKey() < 60 || n.time() < a.getValue() + 40); });
        }
        for (Note n : notes) {
            if (n.lane() < 0 || Double.isNaN(n.time()) || n.time() < -5000 || n.time() > 7.2e6) continue;
            int lane = from <= 9 ? Math.min(n.lane(), to - 1) : n.lane() * to / from % to;
            if (n.time() - last[lane] < 30 || n.time() < end[lane] - 5) continue;
            double len = n.length() < 90 || Double.isNaN(n.length()) ? 0 : Math.min(n.length(), 60000);
            out.add(new Note(n.time(), lane, n.kind().avoid() ? 0 : len, n.pitch(), n.kind()));
            last[lane] = n.time();
            end[lane] = n.time() + len;
        }
        notes.clear();
        notes.addAll(out);
        lanes = to;
    }
}
