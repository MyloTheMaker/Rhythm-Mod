package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Tempo;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** A small MIDI reader that puts up with broken files. */
final class MidiFile {
    /** start and end in beats */
    record Key(double start, double end, int pitch, int velocity) {}
    static final class Track {
        String name = "";
        /** by channel */
        final List<List<Key>> keys = new ArrayList<>();
        final int[] program = new int[16];
        final List<Object[]> texts = new ArrayList<>();
        Track() { for (int i = 0; i < 16; i++) keys.add(new ArrayList<>()); java.util.Arrays.fill(program, -1); }
        List<Key> all() { List<Key> l = new ArrayList<>(); keys.forEach(l::addAll); l.sort(java.util.Comparator.comparingDouble(Key::start)); return l; }
    }
    final List<Track> tracks = new ArrayList<>();
    final Tempo tempo = new Tempo();
    String title = "";

    MidiFile(byte[] d) {
        if (d.length < 14 || d[0] != 'M' || d[1] != 'T' || d[2] != 'h' || d[3] != 'd') throw new IllegalArgumentException("not a MIDI file");
        int division = (d[12] & 255) << 8 | d[13] & 255, at = 8 + int4(d, 4);
        double perBeat = (division & 0x8000) != 0 ? -(byte) (division >> 8) * (division & 255) / 2.0 : Math.max(1, division);
        boolean[] anyTempo = {false};
        while (at + 8 <= d.length) {
            int len = int4(d, at + 4), end = (int) Math.min(d.length, (long) at + 8 + Math.max(0, len));
            if (d[at] == 'M' && d[at + 1] == 'T' && d[at + 2] == 'r') track(d, at + 8, end, perBeat, anyTempo);
            at = Math.max(end, at + 8);
        }
        if (!anyTempo[0]) tempo.bpm(0, 120);
    }

    private void track(byte[] d, int p, int end, double perBeat, boolean[] anyTempo) {
        Track t = new Track();
        tracks.add(t);
        long tick = 0;
        int status = 0;
        double[][] on = new double[16][128];
        int[][] vel = new int[16][128];
        for (double[] a : on) java.util.Arrays.fill(a, -1);
        try {
            while (p < end) {
                long dt = 0;
                int c;
                do { c = d[p++] & 255; dt = dt << 7 | c & 127; } while (c > 127);
                tick += dt;
                double beat = tick / perBeat;
                int s = d[p] & 255;
                if (s > 127) { p++; if (s < 240) status = s; } else s = status;
                if (s == 255 || s == 240 || s == 247) {
                    int type = s == 255 ? d[p++] & 255 : -1, len = 0;
                    do { c = d[p++] & 255; len = len << 7 | c & 127; } while (c > 127);
                    if (p + len > end) break;
                    if (type == 0x51 && len >= 3) { tempo.bpm(beat, 60000000.0 / Math.max(1, (d[p] & 255) << 16 | (d[p + 1] & 255) << 8 | d[p + 2] & 255)); anyTempo[0] = true; }
                    else if (type == 3) { t.name = new String(d, p, len, StandardCharsets.UTF_8).trim(); if (title.isEmpty() && tracks.size() == 1) title = t.name; }
                    else if (type == 5 || type == 1) t.texts.add(new Object[]{beat, new String(d, p, len, StandardCharsets.UTF_8)});
                    else if (type == 0x2F) break;
                    p += len;
                    continue;
                }
                int ch = s & 15, a = d[p++] & 127, v = (s >> 4) == 12 || (s >> 4) == 13 ? 0 : d[p++] & 127;
                switch (s >> 4) {
                    case 9, 8 -> {
                        boolean down = s >> 4 == 9 && v > 0;
                        if (on[ch][a] >= 0) { t.keys.get(ch).add(new Key(on[ch][a], Math.max(beat, on[ch][a] + .01), a, vel[ch][a])); on[ch][a] = -1; }
                        if (down) { on[ch][a] = beat; vel[ch][a] = v; }
                    }
                    case 12 -> { if (t.program[ch] < 0) t.program[ch] = a; }
                    default -> { }
                }
            }
        } catch (ArrayIndexOutOfBoundsException e) { /* cut off in the middle: keep what was there */ }
        for (List<Key> l : t.keys) l.sort(java.util.Comparator.comparingDouble(Key::start).thenComparingInt(Key::pitch));
    }

    private static int int4(byte[] d, int i) { return (d[i] & 255) << 24 | (d[i + 1] & 255) << 16 | (d[i + 2] & 255) << 8 | d[i + 3] & 255; }
}
