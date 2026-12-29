package dev.rhythmmod.song;

import dev.rhythmmod.song.imports.Bundle;
import dev.rhythmmod.song.imports.Draft;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Songs on disk: a folder each, with rhythm.json and its audio. Also packs them up to send to other players. */
public final class Store {
    public static final String JSON = "rhythm.json";
    public static final int MAX_PACK = 64 << 20;

    /** Turns audio the mod can't play into something it can. Gives back Ogg Vorbis. */
    public interface Convert { byte[] convert(String name, byte[] data) throws IOException; }

    /** Endings the mod plays without help. */
    public static boolean plays(String name) { return switch (Bundle.ext(name)) { case "ogg", "oga", "egg", "opus", "mp3", "wav", "flac", "aif", "aiff", "au" -> true; default -> false; }; }

    public static Path save(Draft d, Bundle b, Path songs, Convert c) throws IOException {
        Files.createDirectories(songs);
        String name = d.song.title.replaceAll("[^\\p{L}\\p{N} _.()'-]", "").trim();
        if (name.isEmpty() || name.startsWith(".")) name = "song";
        if (name.length() > 60) name = name.substring(0, 60).trim();
        while (name.endsWith(".")) name = name.substring(0, name.length() - 1);
        Path tmp = Files.createTempDirectory(songs, ".new");
        try {
            int i = 0;
            for (Song.Stem s : d.song.stems) {
                byte[] data = b.bytes(s.file);
                String ext = Bundle.ext(s.file);
                if (!plays(s.file)) { data = c.convert(Bundle.base(s.file), data); ext = "ogg"; }
                if (ext.equals("egg") || ext.equals("oga")) ext = "ogg";
                s.file = (s.part == null ? "music" : s.part.replaceAll("[^A-Za-z0-9_]", "")) + (i++ == 0 ? "" : i) + "." + ext;
                Files.write(tmp.resolve(s.file), data);
            }
            // pictures that cues show; what's too big or can't be found is left out
            java.util.Map<String, String> named = new java.util.HashMap<>();
            for (String p : List.copyOf(d.song.pictures)) {
                byte[] data = b.has(p) ? b.bytes(p) : new byte[0];
                if (named.size() >= 40 || data.length < 8 || data.length > 6 << 20 || (data[0] & 255) != 0x89 || data[1] != 'P') continue;
                String f = "picture" + named.size() + ".png";
                Files.write(tmp.resolve(f), data);
                named.put(p, f);
            }
            d.song.pictures.clear();
            d.song.pictures.addAll(new java.util.TreeSet<>(named.values()));
            d.song.cues.removeIf(q -> q.type().equals("picture") && !named.containsKey(q.text()) && !named.containsValue(q.text()));
            d.song.cues.replaceAll(q -> q.type().equals("picture") && named.containsKey(q.text()) ? new Cue(q.time(), q.type(), q.who(), named.get(q.text()), q.a(), q.b()) : q);
            Files.writeString(tmp.resolve(JSON), d.song.toJson().toString());
            String id = id(tmp);
            // the same song again? keep the one that's there
            for (Path p : folders(songs)) if (id.equals(quietId(p))) { delete(tmp); return p; }
            Path to = songs.resolve(name);
            for (int k = 2; Files.exists(to); k++) to = songs.resolve(name + " " + k);
            return Files.move(tmp, to);
        } catch (IOException | RuntimeException e) { delete(tmp); throw e; }
    }

    public static List<Path> folders(Path songs) {
        if (!Files.isDirectory(songs)) return List.of();
        try (Stream<Path> s = Files.list(songs)) { return s.filter(p -> !p.getFileName().toString().startsWith(".") && Files.isRegularFile(p.resolve(JSON))).sorted().toList(); }
        catch (IOException e) { return List.of(); }
    }

    public static Song load(Path folder) throws IOException {
        Song s = Song.fromJson(Files.readString(folder.resolve(JSON)));
        s.stems.removeIf(x -> !safe(x.file) || !Files.isRegularFile(folder.resolve(x.file)));
        s.pictures.removeIf(x -> !safe(x) || !x.endsWith(".png") || !Files.isRegularFile(folder.resolve(x)));
        s.id = id(folder);
        return s;
    }

    /** The same on every computer that has the same song. */
    public static String id(Path folder) throws IOException {
        try {
            MessageDigest m = MessageDigest.getInstance("SHA-1");
            m.update(Files.readAllBytes(folder.resolve(JSON)));
            try (Stream<Path> l = Files.list(folder)) { for (Path p : l.filter(p -> Bundle.audio(p.getFileName().toString())).sorted(java.util.Comparator.comparing(p -> p.getFileName().toString())).toList()) m.update((p.getFileName() + ":" + Files.size(p)).getBytes(StandardCharsets.UTF_8)); }
            return HexFormat.of().formatHex(m.digest());
        } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
    }
    private static String quietId(Path p) { try { return id(p); } catch (IOException e) { return ""; } }

    private static boolean safe(String n) { return n != null && n.matches("[A-Za-z0-9_][A-Za-z0-9_.-]{0,80}") && !n.contains(".."); }

    public static byte[] pack(Path folder) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Song s = load(folder);
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry(JSON));
            z.write(Files.readAllBytes(folder.resolve(JSON)));
            for (Song.Stem st : s.stems) { z.putNextEntry(new ZipEntry(st.file)); z.write(Files.readAllBytes(folder.resolve(st.file))); if (out.size() > MAX_PACK) throw new IOException("that song is too big to share (over " + (MAX_PACK >> 20) + " MB)"); }
        }
        if (out.size() > MAX_PACK) throw new IOException("that song is too big to share (over " + (MAX_PACK >> 20) + " MB)");
        return out.toByteArray();
    }

    /** Unpacks a song somebody sent. Nothing but the song file and audio, no odd names, and it has to be the song it claims to be. */
    public static Path unpack(byte[] zip, Path songs, String id) throws IOException {
        if (!id.matches("[0-9a-f]{40}")) throw new IOException("bad song id");
        Files.createDirectories(songs);
        Path to = songs.resolve(id);
        if (Files.isRegularFile(to.resolve(JSON))) return to;
        Path tmp = Files.createTempDirectory(songs, ".new");
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
            long total = 0;
            int files = 0;
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                String n = e.getName();
                if (++files > 24 || !safe(n) || !n.equals(JSON) && !(Bundle.audio(n) && plays(n.toLowerCase(Locale.ROOT)))) throw new IOException("that isn't a song");
                byte[] d = z.readNBytes((int) (4L * MAX_PACK - total + 1));
                if ((total += d.length) > 4L * MAX_PACK) throw new IOException("too big");
                Files.write(tmp.resolve(n), d);
            }
            if (!Files.isRegularFile(tmp.resolve(JSON)) || !id(tmp).equals(id)) throw new IOException("the song arrived damaged");
            load(tmp);
            return Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) { delete(tmp); throw e; }
    }

    public static void delete(Path folder) {
        try (Stream<Path> s = Files.walk(folder)) { for (Path p : s.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p); } catch (IOException ignored) {}
    }
    private Store() {}
}
