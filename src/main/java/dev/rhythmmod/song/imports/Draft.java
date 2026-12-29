package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Song;
import java.util.ArrayList;
import java.util.List;

/** A song that was just read, whose stems still point at files in the bundle. */
public final class Draft {
    public final Song song = new Song();
    public final List<String> notes = new ArrayList<>();
    /** Songs whose music is a pile of short sounds (BMS, DTX): when each file starts. They're put together into one recording on import. */
    public record Clip(double time, String file, double length) {}
    public final List<Clip> clips = new ArrayList<>();
    public Draft(String source) { song.source = source; }
    public void stem(String file, String part) {
        if (file == null) return;
        for (Song.Stem s : song.stems) if (s.file.equals(file)) return;
        song.stems.add(new Song.Stem(file, part));
    }
}
