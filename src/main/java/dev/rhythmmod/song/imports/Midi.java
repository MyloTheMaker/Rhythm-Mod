package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Charter;
import dev.rhythmmod.song.SynthTrack;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Any .mid: every channel becomes a part of the band, and the mod plays the music with its own synth. */
final class Midi {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        for (String n : b.charts()) {
            String e = Bundle.ext(n);
            if (!e.equals("mid") && !e.equals("midi") && !e.equals("kar") && !e.equals("rmi") && !e.equals("smf") || taken.contains(n)) continue;
            taken.add(n);
            Importer.attempt(n, problems, () -> {
                byte[] raw = b.bytes(n);
                if (raw.length > 24 && raw[0] == 'R' && raw[1] == 'I') raw = java.util.Arrays.copyOfRange(raw, 20, raw.length);
                MidiFile f = new MidiFile(raw);
                Draft d = new Draft("MIDI");
                d.song.title = Fnf.nice(Bundle.stem(Bundle.base(n)));
                f.tempo.write(d.song, 0);
                for (MidiFile.Track t : f.tracks) for (int ch = 0; ch < 16; ch++) {
                    List<MidiFile.Key> keys = t.keys.get(ch);
                    if (keys.isEmpty()) continue;
                    int program = t.program[ch];
                    if (program < 0) for (MidiFile.Track o : f.tracks) if (o.program[ch] >= 0) { program = o.program[ch]; break; }
                    boolean drums = ch == 9;
                    String name = drums ? "Drums" : t.name.isBlank() || t.name.length() > 28 ? Gm.name(program) : t.name;
                    SynthTrack s = new SynthTrack();
                    s.program = Math.max(0, program);
                    s.drums = drums;
                    for (MidiFile.Key k : keys) { double ms = f.tempo.ms(k.start()); s.notes.add(new double[]{ms, f.tempo.ms(k.end()) - ms, k.pitch(), k.velocity() / 127.0}); }
                    d.song.synth.add(s);
                    Charter.partFrom(d.song, s, name, drums ? "drum_kit" : t.name.toLowerCase(Locale.ROOT).matches(".*(voice|vocal|sing|melody).*") ? "microphone" : Gm.instrument(program));
                }
                Charter.finishParts(d.song);
                out.add(d);
            });
        }
    }
    private Midi() {}
}
