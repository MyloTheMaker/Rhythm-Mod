package dev.rhythmmod.song;

import java.util.List;
import java.util.Random;

/** Plays written notes with simple, made-up sounds. 44.1 kHz, one channel. */
public final class Synth {
    public static final int RATE = 44100;

    /** Everything these tracks play, in one recording. */
    public static short[] render(List<SynthTrack> tracks, double lengthMs) {
        float[] out = new float[(int) Math.min(RATE * 3600L, (long) ((lengthMs + 2500) * RATE / 1000))];
        for (SynthTrack t : tracks) for (double[] n : t.notes) {
            int at = (int) (n[0] * RATE / 1000);
            if (at < 0 || at >= out.length) continue;
            if (t.drums) drum(out, at, (int) n[2], (float) n[3]); else note(out, at, t.program, n[2], n[1], (float) n[3]);
        }
        short[] s = new short[out.length];
        for (int i = 0; i < s.length; i++) { double v = out[i] * .34; s[i] = (short) (32767 * (v > .7 || v < -.7 ? Math.signum(v) * (.7 + .3 * Math.tanh((Math.abs(v) - .7) / .3)) : v)); }
        return s;
    }

    /** One note on its own, for menus. */
    public static short[] pluck(int program, int pitch) { SynthTrack t = new SynthTrack(); t.program = program; t.notes.add(new double[]{0, 300, pitch, .9}); return render(List.of(t), 300); }

    private static void note(float[] o, int at, int program, double pitch, double ms, float vel) {
        double f = 440 * Math.pow(2, (pitch - 69) / 12), w = f / RATE;
        int hold = (int) (Math.max(40, ms) * RATE / 1000), fam = Math.max(0, Math.min(15, program / 8));
        vel = .25f + .75f * vel;
        if (f > 12000) return;
        if (fam == 3 || fam == 4 || fam == 13 || program == 46) { string(o, at, f, hold, vel, fam == 4 ? 1.1f : program >= 28 && program <= 31 ? .75f : .85f, program == 29 || program == 30); return; }
        double decay, attack, release = .06, vib = 0;
        switch (fam) {
            case 0 -> { attack = .002; decay = 1.1; }
            case 1 -> { attack = .001; decay = .8; }
            case 14, 15 -> { attack = .001; decay = .25; }
            case 5, 6 -> { attack = .06; decay = 0; release = .16; vib = .004; }
            case 7 -> { attack = .025; decay = 0; vib = .002; }
            case 8, 9 -> { attack = .03; decay = 0; vib = .004; }
            case 11, 12 -> { attack = .15; decay = 0; release = .35; vib = .003; }
            default -> { attack = .005; decay = 0; }
        }
        int total = Math.min(o.length - at, decay > 0 ? (int) (Math.max(hold / (double) RATE + .15, Math.min(decay * 3, hold / (double) RATE + .5)) * RATE) : hold + (int) (release * RATE));
        double ph = 0, lp = 0, cut = Math.min(.9, w * (fam == 7 ? 26 : 18));
        for (int i = 0; i < total; i++) {
            double t = i / (double) RATE, env = Math.min(1, t / attack);
            if (decay > 0) env *= Math.exp(-t * 3 / decay);
            if (i > hold) env *= Math.max(0, 1 - (i - hold) / (release * RATE + (decay > 0 ? .3 * RATE : 0)));
            ph += w * (1 + (vib > 0 && t > .2 ? vib * Math.sin(t * 34) : 0));
            double p = ph - Math.floor(ph), s = Math.sin(2 * Math.PI * p), v;
            switch (fam) {
                case 0 -> v = s + .5 * Math.sin(4 * Math.PI * p) * Math.exp(-t * 3) + .25 * Math.sin(6 * Math.PI * p) * Math.exp(-t * 5) + .12 * Math.sin(8 * Math.PI * p) * Math.exp(-t * 8);
                case 1 -> v = s + .4 * Math.sin(2 * Math.PI * ph * 4) * Math.exp(-t * 7) + .2 * Math.sin(2 * Math.PI * ph * 9.2) * Math.exp(-t * 18);
                case 2 -> v = .7 * s + .5 * Math.sin(4 * Math.PI * p) + .35 * Math.sin(6 * Math.PI * p) + .2 * Math.sin(12 * Math.PI * p);
                case 5, 6, 7 -> { double saw = saw(p, w); lp += cut * (saw - lp); v = lp * 1.2; }
                case 8 -> { double sq = saw(p, w) - saw((p + .5) % 1, w); lp += Math.min(.9, w * 14) * (sq - lp); v = lp * .8; }
                case 9 -> v = s + .15 * Math.sin(4 * Math.PI * p) + .05 * Math.sin(6 * Math.PI * p);
                case 10 -> v = program == 81 ? saw(p, w) * .8 : (saw(p, w) - saw((p + .5) % 1, w)) * .55;
                case 11, 12 -> { double sw = saw(p, w) + saw((ph * 1.004) % 1, w); lp += Math.min(.6, w * 8) * (sw - lp); v = lp * .7; }
                default -> v = s;
            }
            o[at + i] += (float) (v * env * vel * .42);
        }
    }

    /** A saw wave without the harsh edge. */
    private static double saw(double p, double w) {
        double v = 2 * p - 1;
        if (p < w) { double t = p / w; v -= t + t - t * t - 1; } else if (p > 1 - w) { double t = (p - 1) / w; v -= t * t + t + t + 1; }
        return v;
    }

    /** A plucked string: a burst of noise going round and round, losing its edge each time. */
    private static void string(float[] o, int at, double f, int hold, float vel, float gain, boolean dirt) {
        int len = Math.max(2, (int) Math.round(RATE / f - .5));
        float[] ring = new float[len];
        Random r = new Random((long) (f * 100));
        float last = 0;
        for (int i = 0; i < len; i++) { float n = r.nextFloat() * 2 - 1; last += .55f * (n - last); ring[i] = last; }
        int total = Math.min(o.length - at, hold + RATE / 5), k = 0;
        float damp = (float) Math.pow(.5, 1 / (f * 1.6)), dc = 0;
        for (int i = 0; i < total; i++) {
            float a = ring[k], b = ring[(k + 1) % len];
            ring[k] = (a + b) * .5f * damp * (i > hold ? .93f : 1);
            k = (k + 1) % len;
            dc += .002f * (a - dc);
            float v = a - dc;
            if (dirt) v = (float) Math.tanh(v * 6) * .5f * Math.max(0, 1 - Math.max(0, i - hold) / (RATE / 5f));
            o[at + i] += v * vel * gain * Math.min(1, i / 40f);
        }
    }

    private static void drum(float[] o, int at, int key, float vel) {
        Random r = new Random(key * 31L + at);
        double len, tone = 0, noise, fall = 0, nd, td = 1;
        boolean high = false;
        switch (key) {
            case 35, 36 -> { len = .28; tone = 48; fall = 130; noise = .06; nd = 90; td = 11; }
            case 37, 38, 39, 40 -> { len = .22; tone = 185; fall = 60; noise = .75; nd = 18; td = 24; }
            case 42, 44, 54, 69, 70, 82 -> { len = .07; noise = .4; nd = 60; high = true; }
            case 46 -> { len = .35; noise = .38; nd = 9; high = true; }
            case 49, 52, 55, 57 -> { len = 1.3; noise = .5; nd = 3; high = true; }
            case 51, 53, 59 -> { len = .5; tone = 2100; noise = .2; nd = 9; td = 9; high = true; }
            case 41, 43, 45, 47, 48, 50 -> { len = .35; tone = 70 + (key - 41) * 13; fall = 50; noise = .12; nd = 30; td = 9; }
            case 56 -> { len = .2; tone = 810; noise = 0; nd = 1; td = 16; }
            default -> { len = .12; tone = 300 + (key % 12) * 40; noise = .15; nd = 40; td = 28; }
        }
        int n = Math.min(o.length - at, (int) (len * RATE));
        double ph = 0, last = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) RATE, w = r.nextDouble() * 2 - 1, h = high ? w - last : w, v = noise * h * Math.exp(-t * nd);
            last = w;
            if (tone > 0) { ph += (tone + fall * Math.exp(-t * 38)) / RATE; v += (high ? .12 : .95) * Math.sin(2 * Math.PI * ph) * Math.exp(-t * td); }
            o[at + i] += (float) (v * (.3 + .7 * vel) * Math.min(1, (n - i) / 200.0));
        }
    }
    private Synth() {}
}
