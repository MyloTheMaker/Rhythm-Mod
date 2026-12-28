package dev.rhythmmod.song;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Makes charts: from written notes (MIDI, note block songs) or from nothing but a recording. */
public final class Charter {
    public static final String[] DIFFS = {"easy", "normal", "hard", "expert"};
    private static final double[] GAP_BEATS = {.95, .48, .24, .12}, GAP_MS = {420, 230, 125, 75};

    /** A moment something is played: when, how long, how high, how strong (0..1), how many notes at once. */
    private record Hit(double time, double length, double pitch, double power, int size, int lane) {}

    // ---------------------------------------------------------------- written notes

    /** Adds a part to every difficulty of the song from one synth track, and ties the track's sound to it. */
    public static void partFrom(Song s, SynthTrack t, String name, String instrument) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", ""), id = base.isEmpty() ? base = "part" : base;
        Chart first = s.charts.get(DIFFS[0]);
        int k = 1;
        while (first != null && first.parts.containsKey(id)) id = base + "_" + ++k;
        if (k > 1) name += " " + k;
        t.part = id;
        t.notes.sort(java.util.Comparator.comparingDouble((double[] n) -> n[0]).thenComparingDouble(n -> -n[2]));
        List<Hit> hits = new ArrayList<>();
        for (int i = 0; i < t.notes.size(); ) {
            double[] n = t.notes.get(i);
            int j = i, lane = -1;
            double top = n[2], len = n[1], power = 0;
            for (; j < t.notes.size() && t.notes.get(j)[0] - n[0] < 25; j++) {
                double[] o = t.notes.get(j);
                top = Math.max(top, o[2]);
                len = Math.max(len, o[1]);
                power = Math.max(power, o[3]);
                if (t.drums) { int l = drumLane((int) o[2]); lane = lane < 0 ? l : Math.min(lane, l); }
            }
            hits.add(new Hit(n[0], t.drums ? 0 : len, top, power, j - i, lane));
            i = j;
        }
        spread(s, id, name, instrument, hits);
    }

    /** Parts with next to nothing to play become background; the rest go from busiest tune to quietest, at most 12. */
    public static void finishParts(Song s) {
        Chart top = s.charts.get(DIFFS[3]);
        if (top == null) return;
        List<Part> all = new ArrayList<>(top.parts.values());
        int most = all.stream().mapToInt(p -> p.notes.size()).max().orElse(0);
        all.sort(java.util.Comparator.comparingInt(p -> (p.instrument.equals("drum_kit") ? 1 : 0) * 100000 - p.notes.size()));
        List<String> keep = new ArrayList<>();
        for (Part p : all) if (keep.size() < 12 && p.notes.size() >= Math.min(16, most)) keep.add(p.id);
        for (Chart c : s.charts.values()) {
            List<Part> ps = new ArrayList<>();
            for (String id : keep) if (c.parts.containsKey(id)) ps.add(c.parts.get(id));
            c.parts.clear();
            ps.forEach(c::add);
        }
        for (SynthTrack t : s.synth) if (!keep.contains(t.part)) t.part = null;
    }

    private static int drumLane(int p) {
        return switch (p) { case 35, 36 -> 0; case 37, 38, 39, 40 -> 1; case 42, 44, 46, 51, 53, 54, 56, 59, 69, 70 -> 2; default -> 3; };
    }

    /** One line of hits, thinned out for each difficulty. */
    private static void spread(Song s, String id, String name, String instrument, List<Hit> hits) {
        for (int d = 0; d < 4; d++) {
            Chart c = s.charts.computeIfAbsent(DIFFS[d], k -> new Chart());
            c.speed = new double[]{1, 1.3, 1.6, 2}[d];
            Part p = c.add(new Part(id, name, instrument));
            List<Hit> kept = thin(s, hits, d);
            int lane = 1;
            double pitch = -1;
            for (int i = 0; i < kept.size(); i++) {
                Hit h = kept.get(i);
                double beat = 60000 / s.bpmAt(h.time), next = i + 1 < kept.size() ? kept.get(i + 1).time : h.time + h.length + beat;
                if (h.lane >= 0) lane = h.lane;
                else if (pitch >= 0) {
                    double step = h.pitch - pitch;
                    int move = step == 0 ? 0 : (Math.abs(step) >= 5 ? 2 : 1) * (step > 0 ? 1 : -1);
                    lane += move;
                    // walked off the edge: carry on from the other side, the way a hand would shift
                    if (lane > 3) lane -= move == 2 && lane == 4 ? 1 : 3;
                    if (lane < 0) lane += move == -2 && lane == -1 ? 1 : 3;
                }
                pitch = h.pitch;
                double hold = Math.min(h.length, next - h.time - Math.max(90, beat * .2));
                if (hold < Math.max(280, beat * .7)) hold = 0;
                p.notes.add(new Note(h.time, lane, hold, h.pitch > 0 ? (int) Math.round(h.pitch) : -1));
                if (d >= 2 && hold == 0 && (h.size >= 3 || d == 3 && h.size == 2) && next - h.time > beat * .4) p.notes.add(new Note(h.time, (lane + 2) % 4, 0, -1));
            }
        }
    }

    /** Drops hits that come too fast for a difficulty, keeping the ones on the beat. */
    private static List<Hit> thin(Song s, List<Hit> hits, int d) {
        List<Hit> out = new ArrayList<>();
        for (Hit h : hits) {
            if (d == 0 && h.lane == 2) continue;
            double beat = 60000 / s.bpmAt(h.time), gap = Math.max(GAP_MS[d], beat * GAP_BEATS[d]);
            if (!out.isEmpty() && h.time - out.get(out.size() - 1).time < gap) {
                Hit l = out.get(out.size() - 1);
                double g = out.size() > 1 ? h.time - out.get(out.size() - 2).time : 1e9;
                if (weight(s, h) > weight(s, l) + .01 && g >= gap) out.set(out.size() - 1, h);
                continue;
            }
            out.add(h);
        }
        return out;
    }
    private static double weight(Song s, Hit h) {
        double b = s.beatAt(h.time);
        double w = h.power * .5;
        for (int k = 0; k < 4; k++) { double g = new double[]{4, 2, 1, .5}[k], off = Math.abs(b - Math.rint(b / g) * g); if (off < .06) { w += 1 - k * .22; break; } }
        return w;
    }

    // ---------------------------------------------------------------- recordings

    private static final int N = 1024, HOP = 256;

    /** Listens to a recording (one channel) and writes three parts for it: lead, drums and bass. */
    public static void fromAudio(Song s, float[] x, int rate) {
        // down to about 22 kHz: nothing above 11 kHz says anything about the beat
        int skip = Math.max(1, Math.round(rate / 22050f));
        if (skip > 1) { float[] y = new float[x.length / skip]; for (int i = 0; i < y.length; i++) { float v = 0; for (int j = 0; j < skip; j++) v += x[i * skip + j]; y[i] = v / skip; } x = y; rate /= skip; }
        int frames = Math.max(0, (x.length - N) / HOP);
        if (frames < 200) throw new IllegalArgumentException("that recording is too short to make a chart from");
        double ms = HOP * 1000.0 / rate, center = N * 500.0 / rate, hz = (double) rate / N;
        int[] edge = {1, bin(170, hz), bin(420, hz), bin(1400, hz), bin(4000, hz), Math.min(N / 2, bin(10500, hz))};
        float[][] flux = new float[5][frames];
        float[] all = new float[frames], loud = new float[frames], melody = new float[frames], low = new float[frames], tone = new float[frames];
        float[] re = new float[N], im = new float[N], win = new float[N], prev = new float[N / 2 + 1], mag = new float[N / 2 + 1];
        for (int i = 0; i < N; i++) win[i] = (float) (.5 - .5 * Math.cos(2 * Math.PI * i / N));
        for (int f = 0; f < frames; f++) {
            for (int i = 0; i < N; i++) { re[i] = x[f * HOP + i] * win[i]; im[i] = 0; }
            fft(re, im);
            double e = 0;
            for (int i = 0; i <= N / 2; i++) { double m = Math.hypot(re[i], im[i]); e += m * m; mag[i] = (float) Math.log1p(m * 4); }
            loud[f] = (float) Math.sqrt(e / N);
            for (int b = 0; b < 5; b++) { float v = 0; for (int i = edge[b]; i < edge[b + 1]; i++) v += Math.max(0, mag[i] - prev[i]); flux[b][f] = v / (edge[b + 1] - edge[b]); all[f] += flux[b][f]; }
            melody[f] = peak(mag, bin(260, hz), bin(2200, hz), hz);
            low[f] = peak(mag, 1, bin(260, hz), hz);
            float t = 0; for (int i = edge[1]; i < edge[4]; i++) t += mag[i];
            tone[f] = t / (edge[4] - edge[1]);
            System.arraycopy(mag, 0, prev, 0, prev.length);
        }
        double[] beat = tempo(all, ms); // bpm, offset
        double off = beat[1] + center;
        s.timing.add(new double[]{off % (60000 / beat[0]), beat[0]});
        s.length = Math.max(s.length, x.length * 1000.0 / rate);

        float[] lead = new float[frames], drums = new float[frames];
        for (int f = 0; f < frames; f++) { lead[f] = flux[1][f] * .5f + flux[2][f] + flux[3][f] * .7f; drums[f] = flux[0][f] * 1.4f + flux[3][f] * .6f + flux[4][f]; }
        List<Hit> l = new ArrayList<>(), dr = new ArrayList<>(), ba = new ArrayList<>();
        for (int f : peaks(lead, 1.45f, ms)) {
            int e = f + 4;
            while (e < frames && tone[e] > tone[Math.min(frames - 1, f + 3)] * .82f && lead[e] < lead[f] * .55f) e++;
            l.add(new Hit(snap(s, f * ms + center), (e - f) * ms, melody[Math.min(frames - 1, f + 3)], Math.min(1, lead[f] / 3), 1 + (all[f] > 2.2 * avg(all, f, 40) ? 1 : 0), -1));
        }
        for (int f : peaks(drums, 1.6f, ms)) {
            float a = flux[0][f] / (avg(flux[0], f, 60) + .02f), b = flux[3][f] / (avg(flux[3], f, 60) + .02f), c = flux[4][f] / (avg(flux[4], f, 60) + .02f);
            int lane = a > b && a > c * .8f ? 0 : b > c * .85f ? 1 : loud[f] > 1.5f * avg(loud, f, 60) ? 3 : 2;
            dr.add(new Hit(snap(s, f * ms + center), 0, 0, Math.min(1, drums[f] / 3), 1, lane));
        }
        float[] bass = new float[frames];
        for (int f = 0; f < frames; f++) bass[f] = flux[0][f] + flux[1][f] * .4f;
        for (int f : peaks(bass, 1.6f, ms)) ba.add(new Hit(snap(s, f * ms + center), 0, low[Math.min(frames - 1, f + 4)], Math.min(1, bass[f] / 2), 1, -1));
        spread(s, "lead", "Lead", "electric_guitar", same(l));
        spread(s, "drums", "Drums", "drum_kit", same(dr));
        spread(s, "bass", "Bass", "bass_guitar", same(ba));
        // whose turn it is in a battle: every four bars
        double bar = 240000 / beat[0];
        for (int i = 0; i * 4 * bar < s.length; i++) s.focus.add(new double[]{s.timing.get(0)[0] + i * 4 * bar, i % 2 == 0 ? 1 : 0});
    }

    /** Snapping can put two hits on one spot. */
    private static List<Hit> same(List<Hit> l) {
        List<Hit> o = new ArrayList<>();
        for (Hit h : l) if (o.isEmpty() || h.time - o.get(o.size() - 1).time > 40) o.add(h);
        return o;
    }

    private static int bin(double f, double hz) { return Math.max(1, Math.min(N / 2, (int) Math.round(f / hz))); }

    /** The loudest pitch in a range, as a MIDI number. */
    private static float peak(float[] m, int a, int b, double hz) {
        int k = a;
        for (int i = a; i <= b; i++) if (m[i] > m[k]) k = i;
        double at = k;
        if (k > a && k < b) { double l = m[k - 1], c = m[k], r = m[k + 1], q = l - 2 * c + r; if (q < 0) at += Math.max(-.5, Math.min(.5, .5 * (l - r) / q)); }
        return (float) Math.max(20, 69 + 12 * Math.log(at * hz / 440) / Math.log(2));
    }

    private static float avg(float[] v, int f, int r) { float a = 0; int n = 0; for (int i = Math.max(0, f - r); i <= Math.min(v.length - 1, f + r); i++, n++) a += v[i]; return a / n; }

    /** Moments that stick out from what's around them. */
    private static List<Integer> peaks(float[] v, float over, double ms) {
        int r = (int) (350 / ms), near = Math.max(2, (int) (45 / ms));
        double mean = 0;
        for (float a : v) mean += a;
        mean /= v.length;
        List<Integer> out = new ArrayList<>();
        double[] sum = new double[v.length + 1];
        for (int i = 0; i < v.length; i++) sum[i + 1] = sum[i] + v[i];
        next:
        for (int i = 1; i < v.length - 1; i++) {
            int a = Math.max(0, i - r), b = Math.min(v.length, i + r);
            if (v[i] < over * (sum[b] - sum[a]) / (b - a) + mean * .12 || v[i] < .02) continue;
            for (int j = Math.max(0, i - near); j <= Math.min(v.length - 1, i + near); j++) if (v[j] > v[i] || v[j] == v[i] && j < i) continue next;
            out.add(i);
        }
        return out;
    }

    /** Beats per minute and where the first beat falls (ms). */
    private static double[] tempo(float[] v, double ms) {
        int n = v.length;
        double mean = 0;
        for (float a : v) mean += a;
        mean /= n;
        float[] o = new float[n];
        for (int i = 1; i < n - 1; i++) o[i] = (float) ((v[i - 1] + 2 * v[i] + v[i + 1]) / 4 - mean);
        // which spacing between beats lines up with itself best, with a lean towards ordinary tempos
        double best = -1e18, bpm = 120;
        int maxLag = (int) (2600 / ms);
        double[] ac = new double[Math.min(maxLag, n / 2)];
        int use = Math.min(n, (int) (240000 / ms));
        for (int lag = 1; lag < ac.length; lag++) { double a = 0; for (int i = 0; i + lag < use; i++) a += o[i] * o[i + lag]; ac[lag] = a / (use - lag); }
        for (double b = 70; b <= 190; b += .1) {
            double lag = 60000 / b / ms, score = 0;
            for (int k : new int[]{1, 2, 4}) score += at(ac, lag * k) / (k == 4 ? 1.5 : 1);
            score += .5 * at(ac, lag / 2);
            double lean = Math.log(b / 125) / Math.log(2);
            score *= Math.exp(-.5 * lean * lean / .5);
            if (score > best) { best = score; bpm = b; }
        }
        // sharpen it over the whole song: a tenth of a beat per minute off is half a beat after five minutes
        double[] r = {bpm, 0};
        double top = -1e18;
        for (double b = bpm - .6; b <= bpm + .6; b += .01) { double[] p = phase(o, 60000 / b / ms); if (p[1] > top) { top = p[1]; r[0] = b; r[1] = p[0] * ms; } }
        double whole = Math.rint(r[0]);
        double[] p = phase(o, 60000 / whole / ms);
        if (Math.abs(whole - r[0]) < .12 && p[1] > top * .93) { r[0] = whole; r[1] = p[0] * ms; }
        else r[0] = Math.round(r[0] * 100) / 100.0;
        return r;
    }
    private static double at(double[] a, double i) { int k = (int) i; return k + 1 < a.length ? a[k] + (a[k + 1] - a[k]) * (i - k) : 0; }
    /** Best place for the first beat with this spacing, and how well it fits. */
    private static double[] phase(float[] o, double lag) {
        int bins = 24;
        double[] sum = new double[bins];
        for (int i = 0; i < o.length; i++) if (o[i] > 0) { double f = i / lag; sum[(int) ((f - Math.floor(f)) * bins) % bins] += o[i]; }
        int k = 0;
        double[] sm = new double[bins];
        for (int i = 0; i < bins; i++) { sm[i] = sum[i] + .5 * (sum[(i + 1) % bins] + sum[(i + bins - 1) % bins]); if (sm[i] > sm[k]) k = i; }
        double l = sm[(k + bins - 1) % bins], r = sm[(k + 1) % bins], q = l - 2 * sm[k] + r, sub = q < 0 ? .5 * (l - r) / q : 0;
        double pos = ((k + .5 + sub) / bins % 1 + 1) % 1;
        return new double[]{pos * lag, sm[k]};
    }

    /** Close to a sixteenth or a triplet? Then it's exactly there. */
    private static double snap(Song s, double t) {
        double b = 60000 / s.timing.get(0)[1], o = s.timing.get(0)[0], q = (t - o) / b, a = Math.rint(q * 4) / 4;
        return Math.max(0, Math.abs(a - q) * b < 38 ? o + a * b : t);
    }

    private static final float[] COS = new float[N / 2], SIN = new float[N / 2];
    static { for (int i = 0; i < N / 2; i++) { COS[i] = (float) Math.cos(2 * Math.PI * i / N); SIN[i] = (float) -Math.sin(2 * Math.PI * i / N); } }
    private static void fft(float[] re, float[] im) {
        for (int i = 1, j = 0; i < N; i++) {
            int bit = N >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { float t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= N; len <<= 1) {
            int half = len / 2, step = N / len;
            for (int i = 0; i < N; i += len) for (int k = 0; k < half; k++) {
                float c = COS[k * step], s = SIN[k * step], a = re[i + k + half] * c - im[i + k + half] * s, b = re[i + k + half] * s + im[i + k + half] * c;
                re[i + k + half] = re[i + k] - a; im[i + k + half] = im[i + k] - b;
                re[i + k] += a; im[i + k] += b;
            }
        }
    }
    private Charter() {}
}
