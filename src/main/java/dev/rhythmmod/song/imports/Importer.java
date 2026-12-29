package dev.rhythmmod.song.imports;

import java.util.ArrayList;
import java.util.List;

/** Finds every song in a bundle. Each format looks for its own files and says which it used, so audio lying beside a chart isn't imported twice. */
public final class Importer {
    /** charts already taken by a format */
    interface Format { void read(Bundle b, java.util.Set<String> taken, List<Draft> out, List<String> problems) throws Exception; }

    public static final class Result {
        public final List<Draft> songs = new ArrayList<>();
        public final List<String> problems = new ArrayList<>();
        /** audio that no chart asked for: these get a chart made from what they sound like */
        public final List<String> looseAudio = new ArrayList<>();
    }

    private static final Format[] FORMATS = {Own::read, Fnf::read, Deltarune::read, Osu::read, Games::read, StepMania::read, CloneHero::read, Midi::read, NoteBlock::read, Others::read, Bms::read, Arcade::read, Scores::read, Sheets::read, Tracker::read, Words::read};

    public static Result read(Bundle b) {
        Result r = new Result();
        java.util.Set<String> taken = new java.util.HashSet<>();
        for (Format f : FORMATS) {
            try { f.read(b, taken, r.songs, r.problems); } catch (Exception e) { r.problems.add(e.getMessage() == null ? e.toString() : e.getMessage()); }
        }
        r.problems.addAll(b.problems);
        r.songs.removeIf(d -> { if (d.song.tidy()) return false; r.problems.add(d.song.title + ": no notes in it"); return true; });
        // a level that can't be read isn't turned into a plain chart of its music: that would look like it worked
        if (r.songs.isEmpty() && b.names().stream().noneMatch(n -> Bundle.ext(n).equals("adofai"))) for (String n : b.charts()) if (Bundle.audio(n)) r.looseAudio.add(n);
        // songs that came together stay together
        if (r.songs.size() > 1 && !b.name.equals("import")) { int k = 0; for (Draft d : r.songs) { k++; if (d.song.pack.isBlank()) { d.song.pack = b.name; d.song.order = 10_000 + k; } } }
        return r;
    }

    /** Runs one file through a reader; a broken file is reported and skipped. */
    interface One { void read() throws Exception; }
    static void attempt(String file, List<String> problems, One one) {
        try { one.read(); } catch (Exception | StackOverflowError e) { problems.add(Bundle.base(file) + ": " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())); }
    }
    private Importer() {}
}
