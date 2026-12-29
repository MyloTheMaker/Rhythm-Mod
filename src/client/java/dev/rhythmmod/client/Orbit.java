package dev.rhythmmod.client;

import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Song;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The path for the style with the two planets. One circles the other, half a turn each beat, and every note is where it touches down next:
 * so the corners of the path are the rhythm of the song.
 */
final class Orbit {
    /** when each tile is due, where it is (in tiles), which way the path came in, and which way round and how far the planet goes from there */
    final double[] time, x, y, in, turn;
    final int[] lane;
    /** first note on each tile; the tile of each note, -1 for mines */
    final int[] note, tile;
    private static final Map<Part, Orbit> MADE = new WeakHashMap<>();
    static Orbit of(Song s, Part p) { return MADE.computeIfAbsent(p, k -> new Orbit(s, k)); }

    private Orbit(Song s, Part p) {
        List<Integer> l = new ArrayList<>();
        tile = new int[p.notes.size()];
        for (int i = 0; i < tile.length; i++) {
            Note n = p.notes.get(i);
            if (n.kind().avoid()) { tile[i] = -1; continue; }
            if (l.isEmpty() || n.time() - p.notes.get(l.get(l.size() - 1)).time() > 25) l.add(i);
            tile[i] = l.size();
        }
        int n = l.size() + 1;
        time = new double[n]; x = new double[n]; y = new double[n]; in = new double[n]; turn = new double[n]; lane = new int[n]; note = new int[n];
        note[0] = -1;
        time[0] = l.isEmpty() ? 0 : p.notes.get(l.get(0)).time() - 60000 / s.bpmAt(0) * 2;
        for (int i = 1; i < n; i++) { note[i] = l.get(i - 1); time[i] = p.notes.get(note[i]).time(); lane[i] = p.notes.get(note[i]).lane(); }
        double last = 1; // which way round it went before
        for (int i = 0; i + 1 < n; i++) {
            double half = Math.max(.05, s.beatAt(time[i + 1]) - s.beatAt(time[i])), whole = Math.floor(half / 2), rest = (half - whole * 2) * Math.PI;
            // too sharp to see, or straight back where it came from: go on ahead instead
            if (rest < .5 || rest > Math.PI * 2 - .35) { if (rest < .5 && whole > 0) whole--; rest = whole == 0 && rest < .5 ? Math.max(rest, .55) : Math.PI; }
            double best = 1e9, pick = last;
            for (double side : new double[]{last, -last}) {
                double a = in[i] + Math.PI + side * rest, nx = x[i] + Math.cos(a), ny = y[i] + Math.sin(a), bad = side == last ? 0 : .12;
                for (int k = Math.max(0, i - 22); k < i; k++) { double d = Math.hypot(x[k] - nx, y[k] - ny); if (d < 1.15) bad += (1.2 - d) * (4 - (i - k) * .12); }
                bad += Math.abs(Math.atan2(Math.sin(a), Math.cos(a))) * .22; // on the whole it goes to the right
                if (bad < best) { best = bad; pick = side; }
            }
            last = pick;
            double a = in[i] + Math.PI + pick * rest;
            turn[i] = pick * (rest + whole * Math.PI * 2);
            in[i + 1] = Math.atan2(Math.sin(a), Math.cos(a));
            x[i + 1] = x[i] + Math.cos(a);
            y[i + 1] = y[i] + Math.sin(a);
        }
        turn[n - 1] = last * Math.PI * 2;
    }
    /** The tile a planet stands on at a time. */
    int on(double t) { int a = 0, b = time.length; while (a < b) { int m = (a + b) >>> 1; if (time[m] <= t) a = m + 1; else b = m; } return Math.max(0, a - 1); }
    /** Where the other planet is, as an angle. */
    double angle(double t, double beatMs) {
        int i = on(t);
        if (i + 1 >= time.length || t < time[0]) return in[i] + Math.PI + Math.signum(turn[i]) * (t - time[i]) / beatMs * Math.PI;
        return in[i] + Math.PI + turn[i] * (t - time[i]) / (time[i + 1] - time[i]);
    }
}
