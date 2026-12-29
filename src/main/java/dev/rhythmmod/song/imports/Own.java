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
                // pictures and the look of a level lie beside it
                String dir = Bundle.dir(n);
                d.song.cues.replaceAll(c -> c.type().equals("picture") && b.has(dir + c.text()) ? new dev.rhythmmod.song.Cue(c.time(), c.type(), c.who(), dir + c.text(), c.a(), c.b()) : c);
                for (String p : s.pictures) if (b.has(dir + p)) d.song.pictures.add(dir + p);
                if (s.scene && b.has(dir + dev.rhythmmod.song.Store.LEVEL)) {
                    com.google.gson.JsonObject o = J.parse(b.text(dir + dev.rhythmmod.song.Store.LEVEL));
                    d.level = J.obj(o, "level");
                    d.song.scene = true;
                    for (var e : J.obj(o, "files").entrySet()) if (b.has(dir + e.getValue().getAsString().replaceFirst(":.*", ""))) d.looks.put(e.getKey(), dir + e.getValue().getAsString());
                }
                if (b.has(dir + dev.rhythmmod.song.Talk.FILE)) {
                    d.talk = dev.rhythmmod.song.Talk.parse(b.text(dir + dev.rhythmmod.song.Talk.FILE));
                    for (String f : d.talk.faces.values()) if (b.has(dir + f) && f.endsWith(".png") && d.faces.size() < 60) d.faces.put(f, b.bytes(dir + f));
                }
                out.add(d);
            });
        }
    }
}
