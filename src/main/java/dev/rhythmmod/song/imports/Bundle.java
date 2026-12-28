package dev.rhythmmod.song.imports;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** The files something is imported from: a folder, an archive, or one file and its neighbours. Names use forward slashes. */
public final class Bundle {
    public static final long MAX_BYTES = 600L << 20;
    private static final int MAX_FILES = 6000;
    private interface Data { byte[] read() throws IOException; }

    public final String name;
    private final TreeMap<String, Data> files = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    /** Only charts among these are imported (all of them when null); the rest is there to find audio in. */
    public String only;

    public Bundle(String name) { this.name = name; }

    public static Bundle open(Path p) throws IOException {
        String file = p.getFileName().toString();
        if (Files.isDirectory(p)) {
            Bundle b = new Bundle(file);
            b.folder(p, "", 7);
            return b;
        }
        if (isZip(p)) {
            Bundle b = new Bundle(stem(file));
            try (InputStream in = new BufferedInputStream(Files.newInputStream(p))) { b.zip(in, "", 0, new long[]{0}); }
            return b;
        }
        Bundle b = new Bundle(stem(file));
        b.only = file;
        Path dir = p.toAbsolutePath().getParent();
        b.add(file, () -> read(p));
        if (!audio(file)) {
            b.folder(dir, "", 2);
            // where FNF engines (and the Deltarune mods) keep the music of a chart
            Path up = dir;
            String song = dir.getFileName() == null ? "" : dir.getFileName().toString();
            for (int i = 0; i < 4 && up != null; i++, up = up.getParent()) {
                for (String at : new String[]{"songs/" + song, "songs/" + stem(file), "mus", "music/" + song}) {
                    Path q = up.resolve(at);
                    if (Files.isDirectory(q)) b.folder(q, "~" + i + "/" + at + "/", 3);
                }
            }
        }
        return b;
    }

    private void folder(Path dir, String prefix, int depth) throws IOException {
        try (Stream<Path> s = Files.walk(dir, depth, new FileVisitOption[0])) {
            for (Path f : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                if (files.size() >= MAX_FILES) break;
                String n = prefix + dir.relativize(f).toString().replace('\\', '/');
                add(n, () -> read(f));
            }
        } catch (java.io.UncheckedIOException e) { throw e.getCause(); }
    }

    private void zip(InputStream in, String prefix, int depth, long[] total) throws IOException {
        ZipInputStream z = new ZipInputStream(in, StandardCharsets.UTF_8);
        for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
            if (e.isDirectory()) continue;
            if (files.size() >= MAX_FILES) throw new IOException("Too many files in there");
            String n = prefix + e.getName().replace('\\', '/');
            byte[] d = z.readNBytes((int) Math.min(Integer.MAX_VALUE - 16, MAX_BYTES - total[0] + 1));
            if ((total[0] += d.length) > MAX_BYTES) throw new IOException("That archive is too big");
            if (depth == 0 && d.length > 4 && d[0] == 'P' && d[1] == 'K' && d[2] == 3) zip(new java.io.ByteArrayInputStream(d), n + "/", 1, total);
            else add(n, () -> d);
        }
    }

    private static boolean isZip(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) { byte[] h = in.readNBytes(4); return h.length == 4 && h[0] == 'P' && h[1] == 'K' && h[2] == 3 && h[3] == 4; }
    }
    private static byte[] read(Path p) throws IOException { if (Files.size(p) > MAX_BYTES) throw new IOException(p.getFileName() + " is too big"); return Files.readAllBytes(p); }

    private void add(String n, Data d) { files.putIfAbsent(n, d); }
    public void add(String n, byte[] d) { add(n, () -> d); }
    public void add(String n, String text) { add(n, text.getBytes(StandardCharsets.UTF_8)); }

    public void drop(java.util.function.Predicate<String> which) { files.keySet().removeIf(which); }
    public List<String> names() { return new ArrayList<>(files.keySet()); }
    /** The files that may hold charts. */
    public List<String> charts() { return only == null ? names() : files.containsKey(only) ? new ArrayList<>(List.of(only)) : new ArrayList<>(); }
    public boolean has(String n) { return n != null && files.containsKey(n); }
    public byte[] bytes(String n) throws IOException { Data d = files.get(n); if (d == null) throw new IOException("Missing file: " + n); return d.read(); }
    public String text(String n) throws IOException {
        byte[] b = bytes(n);
        if (b.length > 2 && (b[0] & 255) == 0xFF && (b[1] & 255) == 0xFE) return new String(b, 2, b.length - 2, StandardCharsets.UTF_16LE);
        String s = new String(b, StandardCharsets.UTF_8);
        return s.startsWith("\uFEFF") ? s.substring(1) : s;
    }

    /** A file named inside a chart: beside the chart, else anywhere in here by its last name, any case, any audio ending. */
    public String find(String chart, String wanted) {
        if (wanted == null || wanted.isBlank()) return null;
        String w = wanted.trim().replace('\\', '/'), d = dir(chart);
        if (has(d + w)) return d + w;
        if (has(w)) return w;
        String base = base(w).toLowerCase(Locale.ROOT);
        String best = null;
        for (String n : files.keySet()) if (base(n).equalsIgnoreCase(base)) { if (n.startsWith(d)) return n; if (best == null) best = n; }
        if (best != null) return best;
        for (String n : files.keySet()) if (audio(n) && stem(base(n)).equalsIgnoreCase(stem(base))) { if (n.startsWith(d)) return n; if (best == null) best = n; }
        return best;
    }

    /** Audio files right beside this one. */
    public List<String> audioIn(String dir) {
        List<String> out = new ArrayList<>();
        for (String n : files.keySet()) if (audio(n) && dir(n).equalsIgnoreCase(dir)) out.add(n);
        return out;
    }

    public static String dir(String n) { int i = n.lastIndexOf('/'); return i < 0 ? "" : n.substring(0, i + 1); }
    public static String base(String n) { return n.substring(n.lastIndexOf('/') + 1); }
    public static String stem(String n) { int i = n.lastIndexOf('.'); return i <= 0 ? n : n.substring(0, i); }
    public static String ext(String n) { int i = n.lastIndexOf('.'); return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.ROOT); }
    public static boolean audio(String n) {
        return switch (ext(n)) { case "ogg", "oga", "egg", "mp3", "wav", "flac", "opus", "m4a", "aac", "mp4", "wma", "aif", "aiff", "au", "webm", "mkv", "mov", "mka", "ac3", "ape", "wv", "tta", "mp2", "amr", "3gp", "caf", "alac" -> true; default -> false; };
    }
    /** For comparing names: "Dad-Battle (Remix)" and "dad battle remix" are the same song. */
    public static String plain(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", ""); }
}
