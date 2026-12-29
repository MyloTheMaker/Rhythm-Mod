package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Talk;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Where the dialogue of a song is: beside it, or for the ones in the mod in config/rhythmmod/dialogue once somebody rewrote it. */
final class Stories {
    private static String slug(Library.Entry e) { return e.song().title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_"); }
    static Path folder(Library.Entry e) { return e.folder() != null ? e.folder() : Config.dir().resolve("dialogue"); }
    private static Path file(Library.Entry e) { return folder(e).resolve(e.folder() != null ? Talk.FILE : slug(e) + ".txt"); }
    static String text(Library.Entry e) {
        try {
            Path f = file(e);
            if (Files.isRegularFile(f)) return Files.size(f) > 1 << 20 ? "" : Files.readString(f);
            if (e.folder() == null) try (InputStream in = Stories.class.getResourceAsStream("/assets/rhythmmod/songs/" + slug(e) + ".dialogue.txt")) { if (in != null) return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
        } catch (IOException x) { RhythmMod.LOG.warn("Couldn't read the story of {}: {}", e.song().title, x.toString()); }
        return "";
    }
    static Talk of(Library.Entry e) { return Talk.parse(text(e)); }
    static boolean save(Library.Entry e, String t) {
        try { Files.createDirectories(folder(e)); Files.writeString(file(e), t); return true; } catch (IOException x) { RhythmMod.LOG.warn("Couldn't save the story of {}: {}", e.song().title, x.toString()); return false; }
    }
    private Stories() {}
}
