package dev.rhythmmod.song.imports;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The files something is imported from: a folder, an archive, or one file and its neighbours. Archives inside are opened too, and nothing is
 * read before it's needed, so a whole FNF engine with a gigabyte of pictures is no trouble. Names use forward slashes. Close it when done.
 */
public final class Bundle implements Closeable {
    public static final long MAX_BYTES = 700L << 20;
    private static final int MAX_FILES = 80_000, MAX_NESTED = 2000;
    private interface Data { byte[] read() throws IOException; }

    /** Unpacks what plain Java can't (7z, rar, tar...) into an empty folder. Set by the game, which has the libraries. */
    public interface Unpacker { void unpack(Path archive, Path to) throws IOException; }
    public static Unpacker unpacker = (a, t) -> { throw new IOException(ext(a.toString()).toUpperCase(Locale.ROOT) + " files can't be opened here"); };

    public final String name;
    private final TreeMap<String, Data> files = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final List<Closeable> open = new ArrayList<>();
    private final List<Path> temp = new ArrayList<>();
    /** things that couldn't be opened */
    public final List<String> problems = new ArrayList<>();
    private int nested;
    /** Only charts among these are imported (all of them when null); the rest is there to find audio in. */
    public String only;

    public Bundle(String name) { this.name = name; }

    public static Bundle open(Path p) throws IOException { return open(p, n -> false); }
    /** skip = names (from the folder's top) to leave alone */
    public static Bundle open(Path p, java.util.function.Predicate<String> skip) throws IOException {
        String file = p.toAbsolutePath().getFileName().toString();
        Bundle b = new Bundle(Files.isDirectory(p) ? file : stem(file));
        try {
            if (Files.isDirectory(p)) { b.folder(p, "", 12, skip, true); return b; }
            if (kind(p) != null) { b.archive(p, "", 0); return b; }
            b.only = file;
            Path dir = p.toAbsolutePath().getParent();
            b.add(file, () -> read(p));
            if (audio(file)) { Path words = dir.resolve(stem(file) + ".lrc"); if (Files.isRegularFile(words)) b.add(words.getFileName().toString(), () -> read(words)); }
            else {
                b.folder(dir, "", 2, skip, false);
                // where FNF engines (and the Deltarune mods) keep the music of a chart
                Path up = dir;
                String song = dir.getFileName() == null ? "" : dir.getFileName().toString();
                for (int i = 0; i < 4 && up != null; i++, up = up.getParent()) {
                    for (String at : new String[]{"songs/" + song, "songs/" + stem(file), "mus", "music/" + song}) {
                        Path q = up.resolve(at);
                        if (Files.isDirectory(q)) b.folder(q, "~" + i + "/" + at + "/", 3, n -> false, false);
                    }
                }
            }
            return b;
        } catch (IOException | RuntimeException e) { b.close(); throw e; }
    }

    private void folder(Path dir, String prefix, int depth, java.util.function.Predicate<String> skip, boolean archives) throws IOException {
        List<Path> found = new ArrayList<>();
        try (Stream<Path> s = Files.walk(dir, depth)) {
            for (Path f : (Iterable<Path>) s::iterator) {
                if (files.size() + found.size() >= MAX_FILES) break;
                if (!Files.isRegularFile(f) || skip.test(dir.relativize(f).toString().replace('\\', '/'))) continue;
                found.add(f);
            }
        } catch (java.io.UncheckedIOException e) { throw e.getCause(); }
        for (Path f : found) {
            String n = prefix + dir.relativize(f).toString().replace('\\', '/');
            if (archives && packed(n) && kind(f) != null) inner(f, n, 0); else add(n, () -> read(f));
        }
    }

    /** An archive in a folder or in another archive. One that's broken doesn't spoil the rest. */
    private void inner(Path f, String n, int depth) {
        if (nested++ > MAX_NESTED) return;
        try { archive(f, n + "/", depth + 1); } catch (IOException | RuntimeException e) { problems.add(base(n) + ": " + (e.getMessage() == null ? "can't be opened" : e.getMessage())); }
    }

    private void archive(Path p, String prefix, int depth) throws IOException {
        String kind = kind(p);
        if ("sng".equals(kind)) { sng(p, prefix); return; }
        if (!"zip".equals(kind)) {
            Path to = Files.createTempDirectory("rhythmmod");
            temp.add(to);
            unpacker.unpack(p, to);
            folder(to, prefix, 14, n -> false, depth < 2);
            return;
        }
        ZipFile z = zip(p);
        open.add(z);
        for (Enumeration<? extends ZipEntry> l = z.entries(); l.hasMoreElements(); ) {
            ZipEntry e = l.nextElement();
            String n = e.getName().replace('\\', '/');
            if (e.isDirectory() || n.startsWith("__MACOSX/") || base(n).startsWith("._")) continue;
            if (files.size() >= MAX_FILES) break;
            Data d = () -> { try (InputStream in = z.getInputStream(e)) { byte[] b = in.readNBytes((int) MAX_BYTES + 1); if (b.length > MAX_BYTES) throw new IOException(base(n) + " is too big"); return b; } };
            if (packed(n) && depth < 2) {
                Path t = Files.createTempFile("rhythmmod", ".pack");
                temp.add(t);
                try (InputStream in = z.getInputStream(e)) { copy(in, t); }
                if (kind(t) != null) { inner(t, prefix + n, depth); continue; }
            }
            add(prefix + n, d);
        }
    }
    private static void copy(InputStream in, Path t) throws IOException {
        try (var out = Files.newOutputStream(t)) { byte[] b = new byte[1 << 16]; long all = 0; for (int k; (k = in.read(b)) > 0; ) { if ((all += k) > 3 * MAX_BYTES) throw new IOException("an archive in there is too big"); out.write(b, 0, k); } }
    }

    /** Old archives have names in other alphabets. */
    private static ZipFile zip(Path p) throws IOException {
        try { return new ZipFile(p.toFile(), StandardCharsets.UTF_8); }
        catch (IOException | IllegalArgumentException e) {
            for (String c : new String[]{"windows-31j", "IBM437", "ISO-8859-1"}) try { if (Charset.isSupported(c)) return new ZipFile(p.toFile(), Charset.forName(c)); } catch (IOException | IllegalArgumentException ignored) {}
            throw new IOException("the zip is damaged");
        }
    }

    /** Clone Hero's .sng: a list of files, each scrambled with a key from the start of the file. */
    private void sng(Path p, String prefix) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(p.toFile(), "r")) {
            byte[] h = new byte[26];
            f.readFully(h);
            byte[] key = java.util.Arrays.copyOfRange(h, 10, 26);
            ByteBuffer m = section(f), index = section(f);
            StringBuilder ini = new StringBuilder("[song]\n");
            for (long i = m.getLong(); i > 0; i--) { String k = str(m, m.getInt()), v = str(m, m.getInt()); ini.append(k).append(" = ").append(v).append('\n'); }
            add(prefix + "song.ini", ini.toString());
            for (long i = index.getLong(); i > 0; i--) {
                String n = str(index, index.get() & 255);
                long len = index.getLong(), at = index.getLong();
                if (len < 0 || len > MAX_BYTES || at < 0 || at + len > f.length()) throw new IOException("the .sng is cut off");
                add(prefix + n, () -> {
                    byte[] d = new byte[(int) len];
                    try (RandomAccessFile r = new RandomAccessFile(p.toFile(), "r")) { r.seek(at); r.readFully(d); }
                    for (int k = 0; k < d.length; k++) d[k] ^= (byte) (key[k & 15] ^ k);
                    return d;
                });
            }
        } catch (java.nio.BufferUnderflowException | java.io.EOFException e) { throw new IOException("the .sng is damaged"); }
    }
    private static ByteBuffer section(RandomAccessFile f) throws IOException {
        byte[] n = new byte[8];
        f.readFully(n);
        long len = ByteBuffer.wrap(n).order(ByteOrder.LITTLE_ENDIAN).getLong();
        if (len < 8 || len > 32 << 20) throw new IOException("the .sng is damaged");
        byte[] d = new byte[(int) len];
        f.readFully(d);
        return ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
    }
    private static String str(ByteBuffer b, int n) throws IOException { if (n < 0 || n > b.remaining()) throw new IOException("the .sng is damaged"); byte[] s = new byte[n]; b.get(s); return new String(s, StandardCharsets.UTF_8); }

    /** What kind of archive this is by its first bytes, or null. */
    public static String kind(Path p) {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(p))) {
            byte[] h = in.readNBytes(264);
            if (h.length < 6) return null;
            if (h[0] == 'P' && h[1] == 'K' && (h[2] == 3 && h[3] == 4 || h[2] == 5 && h[3] == 6)) return "zip";
            if (h[0] == 'S' && h[1] == 'N' && h[2] == 'G' && h[3] == 'P' && h[4] == 'K' && h[5] == 'G') return "sng";
            if (h[0] == '7' && h[1] == 'z' && (h[2] & 255) == 0xBC && (h[3] & 255) == 0xAF) return "7z";
            if (h[0] == 'R' && h[1] == 'a' && h[2] == 'r' && h[3] == '!') return "rar";
            if ((h[0] & 255) == 0x1F && (h[1] & 255) == 0x8B || h[0] == 'B' && h[1] == 'Z' && h[2] == 'h' || (h[0] & 255) == 0xFD && h[1] == '7' && h[2] == 'z' && h[3] == 'X') return "tar";
            if (h.length > 262 && h[257] == 'u' && h[258] == 's' && h[259] == 't' && h[260] == 'a' && h[261] == 'r') return "tar";
        } catch (IOException ignored) {}
        return null;
    }
    /** Endings that archives with songs in them have. */
    public static boolean packed(String n) {
        return switch (ext(n)) { case "zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "xz", "osz", "olz", "qp", "mcz", "fnfc", "sng", "mxl", "pez", "mdm", "smzip", "zipx", "synth", "audica", "gp", "mscz", "vpr", "cytoidlevel", "ksz", "rdzip" -> true; default -> false; };
    }

    private static byte[] read(Path p) throws IOException { if (Files.size(p) > MAX_BYTES) throw new IOException(p.getFileName() + " is too big"); return Files.readAllBytes(p); }

    private void add(String n, Data d) { files.putIfAbsent(n, d); }
    public void add(String n, byte[] d) { add(n, () -> d); }
    public void add(String n, String text) { add(n, text.getBytes(StandardCharsets.UTF_8)); }

    public List<String> names() { return new ArrayList<>(files.keySet()); }
    /** The files that may hold charts. */
    public List<String> charts() { return only == null ? names() : files.containsKey(only) ? new ArrayList<>(List.of(only)) : new ArrayList<>(); }
    public boolean has(String n) { return n != null && files.containsKey(n); }
    public byte[] bytes(String n) throws IOException { Data d = files.get(n); if (d == null) throw new IOException("Missing file: " + n); return d.read(); }
    public String text(String n) throws IOException { return decode(bytes(n)); }

    /** Text in whatever alphabet it was saved. */
    static String decode(byte[] b) {
        if (b.length > 2 && (b[0] & 255) == 0xFF && (b[1] & 255) == 0xFE) return new String(b, 2, b.length - 2, StandardCharsets.UTF_16LE);
        if (b.length > 2 && (b[0] & 255) == 0xFE && (b[1] & 255) == 0xFF) return new String(b, 2, b.length - 2, StandardCharsets.UTF_16BE);
        String s;
        try { s = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString(); }
        catch (java.nio.charset.CharacterCodingException e) { // mostly old Japanese charts
            try { s = Charset.forName("windows-31j").newDecoder().decode(ByteBuffer.wrap(b)).toString(); } catch (java.nio.charset.CharacterCodingException | IllegalArgumentException x) { s = new String(b, StandardCharsets.UTF_8); }
        }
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
    /** The music for a chart that doesn't (or wrongly) say what it is: the only audio there, else the one named like the chart, else the biggest guess by name. */
    public String music(String chart) {
        List<String> l = audioIn(dir(chart));
        if (l.size() == 1) return l.get(0);
        String s = plain(stem(base(chart)));
        for (String n : l) if (plain(stem(base(n))).equals(s)) return n;
        for (String k : new String[]{"music", "song", "audio", "base", "track", "bgm"}) for (String n : l) if (stem(base(n)).equalsIgnoreCase(k)) return n;
        return null;
    }

    @Override public void close() {
        for (Closeable c : open) try { c.close(); } catch (IOException ignored) {}
        for (Path t : temp) try (Stream<Path> s = Files.walk(t)) { for (Path p : s.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p); } catch (IOException ignored) {}
        open.clear();
        temp.clear();
    }

    public static String dir(String n) { int i = n.lastIndexOf('/'); return i < 0 ? "" : n.substring(0, i + 1); }
    public static String base(String n) { return n.substring(n.lastIndexOf('/') + 1); }
    public static String stem(String n) { int i = n.lastIndexOf('.'); return i <= 0 ? n : n.substring(0, i); }
    public static String ext(String n) { int i = n.lastIndexOf('.'); return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.ROOT); }
    public static boolean audio(String n) {
        return switch (ext(n)) { case "ogg", "oga", "egg", "mp3", "wav", "flac", "opus", "m4a", "aac", "mp4", "wma", "aif", "aiff", "au", "webm", "mkv", "mov", "mka", "ac3", "ape", "wv", "tta", "mp2", "amr", "3gp", "caf", "alac", "avi", "mpg", "mpeg", "flv", "wmv", "ogv", "weba" -> true; default -> false; };
    }
    /** For comparing names: "Dad-Battle (Remix)" and "dad battle remix" are the same song. */
    public static String plain(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", ""); }
}
