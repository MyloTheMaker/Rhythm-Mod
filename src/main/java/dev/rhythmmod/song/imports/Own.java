package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Song;
import java.util.List;
import java.util.Set;

/** Songs saved by this mod (rhythm.json beside its audio), for passing them on. */
final class Own {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        for (String n : b.charts()) {
            if (!Bundle.base(n).equalsIgnoreCase("rhythm.json")) continue;
            taken.add(n);
            Importer.attempt(n, problems, () -> {
                Song s = Song.fromJson(b.text(n));
                Draft d = new Draft(s.source);
                d.song.title = s.title; d.song.artist = s.artist; d.song.length = s.length; d.song.pack = s.pack; d.song.order = s.order; d.song.preview = s.preview; d.song.cues.addAll(s.cues);
                d.song.timing.addAll(s.timing); d.song.lyrics.addAll(s.lyrics); d.song.focus.addAll(s.focus);
                d.song.charts.putAll(s.charts); d.song.synth.addAll(s.synth);
                for (Song.Stem st : s.stems) d.stem(b.find(n, st.file), st.part);
                out.add(d);
            });
        }
    }
}
