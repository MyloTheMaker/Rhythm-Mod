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
            if (d.level != null) level(d, b, tmp);
            if (d.talk != null && !d.talk.isEmpty()) {
                for (var e : d.faces.entrySet()) if (safe(e.getKey()) && e.getKey().endsWith(".png") && !Files.exists(tmp.resolve(e.getKey()))) Files.write(tmp.resolve(e.getKey()), e.getValue());
                Files.writeString(tmp.resolve(Talk.FILE), d.talk.text());
            }
            Files.writeString(tmp.resolve(JSON), d.song.toJson().toString());
            String id = id(tmp);
            // the same song again? keep the one that's there
            for (Path p : folders(songs)) if (id.equals(quietId(p))) {
                // it may have come without its story, from a mod or before those were read
                if (Files.exists(tmp.resolve(Talk.FILE)) && !Files.exists(p.resolve(Talk.FILE))) { for (String f : d.faces.keySet()) if (Files.exists(tmp.resolve(f)) && !Files.exists(p.resolve(f))) Files.copy(tmp.resolve(f), p.resolve(f)); Files.copy(tmp.resolve(Talk.FILE), p.resolve(Talk.FILE)); }
                delete(tmp);
                return p;
            }
            Path to = songs.resolve(name);
            for (int k = 2; Files.exists(to); k++) to = songs.resolve(name + " " + k);
            return Files.move(tmp, to);
        } catch (IOException | RuntimeException e) { delete(tmp); throw e; }
    }

    /** Saves a song from the editor: next to the one it was made from, or in its place. */
    public static Path keep(Song s, Path from, Path songs, boolean replace) throws IOException { return keep(s, from, songs, replace, null); }
    /** level = its track and what goes with it, or null to leave that as it is */
    public static Path keep(Song s, Path from, Path songs, boolean replace, com.google.gson.JsonObject level) throws IOException {
        Files.createDirectories(songs);
        Path tmp = Files.createTempDirectory(songs, ".new");
        try {
            if (from != null) try (Stream<Path> l = Files.list(from)) { for (Path p : l.toList()) if (!p.getFileName().toString().equals(JSON) && Files.isRegularFile(p)) Files.copy(p, tmp.resolve(p.getFileName().toString())); }
            if (level != null) Files.writeString(tmp.resolve(LEVEL), level.toString());
            Files.writeString(tmp.resolve(JSON), s.toJson().toString());
            load(tmp);
            String name = s.title.replaceAll("[^\\p{L}\\p{N} _.()'-]", "").replaceAll("^[. ]+|[. ]+$", "");
            if (name.isEmpty()) name = "song";
            if (name.length() > 60) name = name.substring(0, 60).trim();
            if (replace && from != null) { Path old = songs.resolve(".old" + System.nanoTime()); Files.move(from, old); try { Files.move(tmp, from); } catch (IOException e) { Files.move(old, from); throw e; } delete(old); return from; }
            Path to = songs.resolve(name);
            for (int k = 2; Files.exists(to); k++) to = songs.resolve(name + " " + k);
            return Files.move(tmp, to);
        } catch (IOException | RuntimeException e) { delete(tmp); throw e; }
    }
    /** A song as one file to give to somebody. */
    public static Path share(Path folder, Path to) throws IOException {
        Files.createDirectories(to);
        Path z = to.resolve(folder.getFileName() + ".zip");
        try (ZipOutputStream o = new ZipOutputStream(Files.newOutputStream(z)); Stream<Path> l = Files.list(folder)) { for (Path p : l.sorted().toList()) if (Files.isRegularFile(p)) { o.putNextEntry(new ZipEntry(p.getFileName().toString())); Files.copy(p, o); } }
        return z;
    }
    public static final String LEVEL = "level.json";
    private static final long LOOKS = 220L << 20;
    /** A level and its pictures. They stay on this computer; other players get the notes and the music. */
    private static void level(Draft d, Bundle b, Path to) throws IOException {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject(), files = new com.google.gson.JsonObject();
        long all = 0;
        int k = 0;
        for (var e : d.looks.entrySet()) {
            if (k >= 900 || all > LOOKS) { d.notes.add(d.song.title + ": it has more pictures than fit, so some are left out"); break; }
            try {
                String file = e.getValue().replaceFirst("(\\.png):[\\d.]+$", "$1"), size = e.getValue().substring(file.length());
                byte[] raw = picture(b.bytes(file));
                if (raw == null) continue;
                String f = "look" + k++ + ".png";
                Files.write(to.resolve(f), raw);
                all += raw.length;
                files.addProperty(e.getKey(), f + (size.isEmpty() ? scaled(b.bytes(file), raw) : size));
            } catch (IOException | RuntimeException | LinkageError x) { /* one broken picture isn't worth the song */ }
        }
        o.add("files", files);
        o.add("level", d.level);
        Files.writeString(to.resolve(LEVEL), o.toString());
    }
    /** ":1.5" behind the name when the picture was made that much smaller. */
    private static String scaled(byte[] was, byte[] is) {
        if (was == is || was.length < 24) return "";
        int w = java.nio.ByteBuffer.wrap(is).getInt(16), o = 0;
        if ((was[0] & 255) == 0x89) o = java.nio.ByteBuffer.wrap(was).getInt(16);
        else try (var in = javax.imageio.ImageIO.createImageInputStream(new ByteArrayInputStream(was))) { var r = javax.imageio.ImageIO.getImageReaders(in); if (r.hasNext()) { var q = r.next(); q.setInput(in); o = q.getWidth(0); q.dispose(); } } catch (IOException x) { return ""; }
        return o <= w || w <= 0 ? "" : ":" + (double) o / w;
    }
    /** As a PNG no bigger than 2048 either way, or null when it isn't a picture. */
    static byte[] picture(byte[] d) throws IOException {
        boolean png = d.length > 24 && (d[0] & 255) == 0x89 && d[1] == 'P';
        if (png) { int w = java.nio.ByteBuffer.wrap(d).getInt(16), h = java.nio.ByteBuffer.wrap(d).getInt(20); if (w > 0 && h > 0 && w <= 2048 && h <= 2048) return d; if (w <= 0 || h <= 0 || (long) w * h > 120_000_000L) return null; }
        java.awt.image.BufferedImage i = javax.imageio.ImageIO.read(new ByteArrayInputStream(d));
        if (i == null) return null;
        double f = Math.min(1, 2048.0 / Math.max(i.getWidth(), i.getHeight()));
        java.awt.image.BufferedImage o = new java.awt.image.BufferedImage(Math.max(1, (int) (i.getWidth() * f)), Math.max(1, (int) (i.getHeight() * f)), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = o.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(i, 0, 0, o.getWidth(), o.getHeight(), null);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // the size it had matters for how big it is in the level
        javax.imageio.ImageIO.write(o, "png", out);
        return out.toByteArray();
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
