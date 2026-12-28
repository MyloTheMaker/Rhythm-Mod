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
        int from = Math.max(1, lanes), to = Math.max(4, Math.min(9, from));
        notes.sort(java.util.Comparator.comparingDouble(Note::time).thenComparingInt(Note::lane));
        List<Note> out = new ArrayList<>();
        double[] last = new double[to], end = new double[to];
        java.util.Arrays.fill(last, -1e9);
        java.util.Arrays.fill(end, -1e9);
        for (Note n : notes) {
            if (n.lane() < 0 || Double.isNaN(n.time()) || n.time() < -5000 || n.time() > 7.2e6) continue;
            int lane = from <= 9 ? Math.min(n.lane(), to - 1) : n.lane() * to / from % to;
            if (n.time() - last[lane] < 30 || n.time() < end[lane] - 5) continue;
            double len = n.length() < 90 || Double.isNaN(n.length()) ? 0 : Math.min(n.length(), 60000);
            out.add(new Note(n.time(), lane, len, n.pitch()));
            last[lane] = n.time();
            end[lane] = n.time() + len;
        }
        notes.clear();
        notes.addAll(out);
        lanes = to;
    }
}
