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
    /** the level this came from, for the ones that are shown the way they were made, and its pictures: name there, file in the bundle */
    public com.google.gson.JsonObject level;
    public final java.util.Map<String, String> looks = new java.util.LinkedHashMap<>();
    /** what's said before and after it, and the portraits: file name, PNG */
    public dev.rhythmmod.song.Talk talk;
    public final java.util.Map<String, byte[]> faces = new java.util.LinkedHashMap<>();
    public Draft(String source) { song.source = source; }
    public void stem(String file, String part) {
        if (file == null) return;
        for (Song.Stem s : song.stems) if (s.file.equals(file)) return;
        song.stems.add(new Song.Stem(file, part));
    }
}
