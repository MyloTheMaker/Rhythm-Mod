package dev.rhythmmod.song;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the targets of a rail shooter are. Everything is measured in half screens from the middle: x to the right, y down.
 * They come out of the distance and are where they belong when their note is played, so there's time to aim before you shoot.
 */
public final class Rails {
    /** how big a target is when it's time to shoot it */
    public static final double SIZE = .105;
    /** where the road disappears */
    public static final double GONE = -.16;
    private static final double TOP = -.76, BOTTOM = .3, WIDE = 1.12;
    private final List<Note> notes;
    /** x, y, and how they wander while they're held: how far and how fast */
    private final double[][] at;

    public Rails(Part p) { this(p.notes, p.lanes); }
    public Rails(List<Note> notes, int lanes) {
        this.notes = notes;
        at = new double[notes.size()][];
        // high notes are up, low ones are down
        double low = 1e9, high = -1e9;
        for (Note n : notes) if (n.pitch() >= 0) { low = Math.min(low, n.pitch()); high = Math.max(high, n.pitch()); }
        double x = 0, y = -.2, was = -1e9;
        int head = -1;
        for (int i = 0; i < at.length; i++) {
            Note n = notes.get(i);
            if (n.kind().avoid()) continue;
            if (head >= 0 && n.time() - notes.get(head).time() < 12) { at[i] = at[head]; continue; } // two at once are one target
            double r = noise(i, 1), q = noise(i, 2), gap = Math.max(0, n.time() - was) / 1000;
            double ox = x, oy = y, tx = ((n.lane() + .5) / lanes * 2 - 1) * .92 + (r - .5) * .5, ty = high - low < 3 || n.pitch() < 0 ? TOP + (BOTTOM - TOP) * q : BOTTOM - (BOTTOM - TOP) * ((n.pitch() - low) / (high - low) * .8 + q * .2);
            // never further than a hand can go in that time, and never on top of the one before
            double far = Math.min(1.15, .16 + gap * 1.05), dx = tx - x, dy = ty - y, d = Math.hypot(dx, dy), least = Math.min(.3, .17 + gap * .1);
            if (d < 1e-3) { dx = 1; dy = 0; d = 1; }
            double go = Math.max(least, Math.min(far, d)) / d;
            if (i > 0) { x += dx * go; y += dy * go; } else { x = 0; y = -.2; }
            if (Math.abs(x) > WIDE) x = Math.signum(x) * (2 * WIDE - Math.abs(x));
            if (y < TOP) y = 2 * TOP - y; else if (y > BOTTOM) y = 2 * BOTTOM - y;
            if (i > 0 && Math.hypot(x - ox, y - oy) < .15) { x = ox + (ox > 0 ? -.24 : .24); y = oy; } // it bounced back to where it was
            double wave = Math.min(.34, n.length() / 1000 * .3) * (x > 0 ? -1 : 1);
            at[i] = new double[]{x, y, n.length() > 0 ? wave : 0, 1100 + q * 500};
            double[] e = held(i, n.end());
            x = e[0]; y = e[1]; was = n.end(); head = i;
        }
        for (int i = 0; i < at.length; i++) if (at[i] == null) { // things not to shoot stay out of the way of everything near them
            double t = notes.get(i).time(), best = -1;
            for (int k = 0; k < 12; k++) {
                double mx = (noise(i, 3 + k) * 2 - 1) * WIDE, my = TOP + (BOTTOM - TOP) * noise(i, 20 + k), near = 9;
                for (int j = i - 1; j >= 0 && notes.get(j).end() > t - 900; j--) if (at[j] != null) near = Math.min(near, Math.hypot(at[j][0] - mx, at[j][1] - my));
                for (int j = i + 1; j < at.length && notes.get(j).time() < t + 900; j++) if (at[j] != null) near = Math.min(near, Math.hypot(at[j][0] - mx, at[j][1] - my));
                if (near > best) { best = near; at[i] = new double[]{mx, my, 0, 1000}; }
                if (near > .5) break;
            }
        }
    }
    private static double noise(int i, int k) { long h = i * 0x9E3779B97F4A7C15L + k * 0xC2B2AE3D27D4EB4FL; h ^= h >>> 29; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 32; return (h >>> 11) / (double) (1L << 53); }

    private double[] held(int i, double t) {
        double[] a = at[i];
        double s = Math.max(0, Math.min(notes.get(i).length(), t - notes.get(i).time()));
        if (a[2] == 0 || s == 0) return new double[]{a[0], a[1]};
        double f = s / a[3] * Math.PI;
        return new double[]{a[0] + a[2] * (1 - Math.cos(f)) / 2 * 1.4, Math.min(BOTTOM, a[1] + Math.abs(a[2]) * .55 * Math.sin(f))};
    }
    /** How big things look at a distance (0 = here, 1 = just coming up). */
    public static double near(double d) { return 1 / (1 + 2.6 * Math.max(-.25, d)); }
    /** Where a target is right now: x, y, how big it looks (1 = here). d = how far away it is, see near. */
    public double[] at(int i, double d, double t) {
        double[] p = held(i, t);
        double s = d <= 0 ? 1 : near(d);
        return new double[]{p[0] * s, GONE + (p[1] - GONE) * s, s};
    }
    /** Where somebody who never misses would point. show = how long before their time targets come into view */
    public double[] eye(double t, double show) {
        int lo = 0, hi = notes.size();
        while (lo < hi) { int m = (lo + hi) >>> 1; if (notes.get(m).time() <= t) lo = m + 1; else hi = m; }
        int b = lo, a = lo - 1;
        while (b < notes.size() && notes.get(b).kind().avoid()) b++;
        while (a >= 0 && notes.get(a).kind().avoid()) a--;
        double[] from = a < 0 ? new double[]{0, GONE} : at(a, 0, t), to = b >= notes.size() ? from : at(b, (notes.get(b).time() - t) / show, t);
        if (b >= notes.size()) return new double[]{from[0], from[1]};
        if (a >= 0 && t < notes.get(a).end()) return new double[]{from[0], from[1]};
        double end = a < 0 ? notes.get(b).time() - 900 : notes.get(a).end(), left = notes.get(b).time() - 45, len = Math.min(700, Math.max(1, left - end)), f = Math.max(0, Math.min(1, (t - (left - len)) / len));
        f = f * f * (3 - 2 * f);
        return new double[]{from[0] + (to[0] - from[0]) * f, from[1] + (to[1] - from[1]) * f};
    }

    /** One hand can only aim at one thing at a time: chords become one target, held ones end before the next, and what's too fast goes. */
    public static void one(Part p, double gap) {
        p.notes.sort(java.util.Comparator.comparingDouble(Note::time).thenComparingInt(Note::lane));
        List<Note> out = new ArrayList<>(), mines = new ArrayList<>();
        for (Note n : p.notes) {
            if (n.kind().avoid()) { mines.add(n); continue; }
            Note q = out.isEmpty() ? null : out.get(out.size() - 1);
            if (q != null && n.time() - q.time() < gap - 1) { if (n.time() - q.time() < 35 && n.length() > q.length()) out.set(out.size() - 1, new Note(q.time(), q.lane(), n.length(), q.pitch(), q.kind())); continue; }
            if (q != null && q.end() > n.time() - 170) { double len = n.time() - 170 - q.time(); out.set(out.size() - 1, new Note(q.time(), q.lane(), len < 260 ? 0 : len, q.pitch(), q.kind())); }
            out.add(n.length() < 260 ? new Note(n.time(), n.lane(), 0, n.pitch(), n.kind()) : n);
        }
        mines.removeIf(m -> out.stream().anyMatch(n -> m.time() > n.time() - 150 && m.time() < n.end() + 150));
        p.notes.clear();
        p.notes.addAll(out);
        p.notes.addAll(mines);
        p.tidy();
    }
    /** How close together shots may be. */
    public static double gap(String diff) { return switch (diff) { case "easy" -> 420; case "normal" -> 290; case "hard" -> 200; default -> 145; }; }
}
