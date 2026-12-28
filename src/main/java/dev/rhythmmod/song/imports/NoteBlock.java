package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Charter;
import dev.rhythmmod.song.SynthTrack;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/** Note Block Studio songs (.nbs), old and new. */
final class NoteBlock {
    /** note block sound -> General MIDI program (-1 = drums), the drum it is, our instrument, name */
    private static final Object[][] SOUNDS = {{0, 0, "piano", "Piano"}, {32, 0, "bass_guitar", "Bass"}, {-1, 36, "drum_kit", "Drums"}, {-1, 38, "drum_kit", "Drums"}, {-1, 42, "drum_kit", "Drums"},
        {24, 0, "acoustic_guitar", "Guitar"}, {73, 0, "flute", "Flute"}, {9, 0, "xylophone", "Bells"}, {14, 0, "xylophone", "Chimes"}, {13, 0, "xylophone", "Xylophone"}, {11, 0, "xylophone", "Vibraphone"},
        {-1, 56, "drum_kit", "Drums"}, {111, 0, "saxophone", "Didgeridoo"}, {80, 0, "keytar", "Bit"}, {105, 0, "banjo", "Banjo"}, {4, 0, "launchpad", "Pling"}};

    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        for (String n : b.charts()) {
            if (!Bundle.ext(n).equals("nbs")) continue;
            taken.add(n);
            Importer.attempt(n, problems, () -> out.add(one(b, n)));
        }
    }

    private static String str(ByteBuffer d) { byte[] s = new byte[Math.max(0, Math.min(d.remaining(), d.getInt()))]; d.get(s); return new String(s, StandardCharsets.UTF_8).trim(); }

    private static Draft one(Bundle b, String n) throws Exception {
        ByteBuffer d = ByteBuffer.wrap(b.bytes(n)).order(ByteOrder.LITTLE_ENDIAN);
        int version = 0;
        if (d.getShort() == 0) { version = d.get(); d.get(); if (version >= 3) d.getShort(); }
        int layers = d.getShort();
        Draft r = new Draft("Note Block Studio");
        String name = str(d), author = str(d), original = str(d);
        str(d);
        r.song.title = name.isEmpty() ? Fnf.nice(Bundle.stem(Bundle.base(n))) : name;
        r.song.artist = original.isEmpty() ? author : original;
        double tps = Math.max(.25, (d.getShort() & 0xFFFF) / 100.0);
        d.get(); d.get();
        int sig = Math.max(1, d.get());
        for (int i = 0; i < 5; i++) d.getInt();
        str(d);
        if (version >= 4) { d.get(); d.get(); d.getShort(); }
        List<int[]> notes = new ArrayList<>(); // tick, layer, sound, key, velocity
        for (int tick = -1, j; (j = d.getShort()) != 0; ) {
            tick += j;
            for (int layer = -1, k; (k = d.getShort()) != 0; ) {
                layer += k;
                int sound = d.get() & 255, key = d.get(), vel = 100;
                if (version >= 4) { vel = d.get(); d.get(); d.getShort(); }
                notes.add(new int[]{tick, layer, sound, key, vel});
            }
        }
        int[] volume = new int[Math.max(0, layers)];
        java.util.Arrays.fill(volume, 100);
        try { for (int i = 0; i < layers; i++) { str(d); if (version >= 4) d.get(); volume[i] = d.get(); if (version >= 2) d.get(); } } catch (java.nio.BufferUnderflowException e) { /* old files leave the layers out */ }
        // the usual layout: 4 ticks a beat; a beat that would be silly fast or slow is counted differently
        double bpm = tps * 60 / 4;
        while (bpm > 200) bpm /= 2;
        while (bpm < 70) bpm *= 2;
        r.song.timing.add(new double[]{0, bpm});
        TreeMap<Integer, SynthTrack> tracks = new TreeMap<>();
        for (int[] x : notes) {
            Object[] s = SOUNDS[x[2] < SOUNDS.length ? x[2] : 0];
            boolean drum = (int) s[0] < 0;
            SynthTrack t = tracks.computeIfAbsent(drum ? 1000 : x[2] < SOUNDS.length ? x[2] : 0, k -> new SynthTrack());
            t.drums = drum;
            t.program = Math.max(0, (int) s[0]);
            int pitch = drum ? (int) s[1] : x[3] + 21 + switch (x[2]) { case 1, 5, 12 -> -12; case 6, 7, 8, 9 -> 12; default -> 0; };
            t.notes.add(new double[]{x[0] * 1000.0 / tps, drum ? 100 : 420, Math.max(12, Math.min(115, pitch)), Math.min(1, x[4] / 100.0 * (x[1] < volume.length ? volume[x[1]] : 100) / 100.0)});
        }
        tracks.forEach((k, t) -> { r.song.synth.add(t); Object[] s = k == 1000 ? SOUNDS[2] : SOUNDS[k]; Charter.partFrom(r.song, t, (String) s[3], (String) s[2]); });
        Charter.finishParts(r.song);
        return r;
    }
    private NoteBlock() {}
}
