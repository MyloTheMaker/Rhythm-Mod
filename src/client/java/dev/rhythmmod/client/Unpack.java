package dev.rhythmmod.client;

import com.github.junrar.Archive;
import com.github.junrar.rarfile.FileHeader;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.CompressorStreamFactory;

/** Opens the archives plain Java can't: 7z, rar (old and new) and tar in its wrappings. Only ever writes inside the folder it's given. */
final class Unpack {
    private static final long MOST = 6L << 30;
    private static final int FILES = 60_000;

    private static final class Out {
        final Path root;
        long bytes;
        int files;
        Out(Path root) { this.root = root.toAbsolutePath().normalize(); }
        /** Where a file goes, or null if it has no business here. */
        Path place(String name) throws IOException {
            StringBuilder s = new StringBuilder();
            for (String part : name.replace('\\', '/').split("/")) {
                String p = part.replaceAll("[<>:\"|?*\\x00-\\x1f]", "_").replaceAll("[. ]+$", "");
                if (part.equals("..") || part.equals(".") || p.isEmpty()) continue;
                s.append(s.isEmpty() ? "" : "/").append(p);
            }
            if (s.isEmpty()) return null;
            Path to = root.resolve(s.toString()).normalize();
            if (!to.startsWith(root)) return null;
            if (++files > FILES) throw new IOException("there are too many files in it");
            Files.createDirectories(to.getParent());
            return to;
        }
        OutputStream open(Path to) throws IOException {
            OutputStream o = Files.newOutputStream(to);
            return new java.io.FilterOutputStream(o) {
                @Override public void write(byte[] b, int off, int n) throws IOException { if ((bytes += n) > MOST) throw new IOException("it unpacks to more than " + (MOST >> 30) + " GB"); out.write(b, off, n); }
                @Override public void write(int b) throws IOException { bytes++; out.write(b); }
            };
        }
    }

    /** Most pictures, videos of cutscenes and programs aren't songs: leaving them out saves most of the work. Small pictures may be overlays, and scripts say when. */
    private static boolean want(String n, long size) {
        if (dev.rhythmmod.song.imports.Bundle.ext(n).equals("png")) return size > 0 && size < 3 << 20 && !n.toLowerCase().replace('\\', '/').matches(".*/(characters|icons|noteskins|notesplashes|dialogue|credits|storymenu|menucharacters|mainmenu|achievements|freeplay)/.*");
        return switch (dev.rhythmmod.song.imports.Bundle.ext(n)) { case "jpg", "jpeg", "gif", "webp", "bmp", "astc", "dds", "exe", "dll", "so", "dylib", "ndll", "ttf", "otf", "fnt", "frag", "vert", "glsl", "swf", "pdb", "psd", "fla", "avi", "wmv", "mkv" -> false; default -> true; };
    }

    static void unpack(Path archive, Path to) throws IOException {
        Out o = new Out(to);
        String kind = dev.rhythmmod.song.imports.Bundle.kind(archive);
        try {
            if ("7z".equals(kind)) seven(archive, o); else if ("rar".equals(kind)) rar(archive, o); else tar(archive, o);
        } catch (IOException e) { throw e; } catch (Exception | LinkageError e) { throw new IOException("it can't be unpacked (" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()) + ")", e); }
    }

    @SuppressWarnings("deprecation")
    private static void seven(Path a, Out o) throws IOException {
        try (SevenZFile z = new SevenZFile(a.toFile())) {
            byte[] b = new byte[1 << 16];
            for (SevenZArchiveEntry e; (e = z.getNextEntry()) != null; ) {
                if (e.isDirectory() || e.getName() == null || !want(e.getName(), e.getSize())) continue;
                Path to = o.place(e.getName());
                if (to == null) continue;
                try (OutputStream out = o.open(to)) { for (int k; (k = z.read(b)) > 0; ) out.write(b, 0, k); }
            }
        }
    }

    private static void rar(Path a, Out o) throws Exception {
        try (Archive r = new Archive(a.toFile())) {
            if (r.isEncrypted()) throw new IOException("it has a password");
            for (FileHeader h : r.getFileHeaders()) {
                if (h.isDirectory() || !want(h.getFileName(), h.getFullUnpackSize())) continue;
                Path to = o.place(h.getFileName());
                if (to == null) continue;
                try (OutputStream out = o.open(to)) { r.extractFile(h, out); }
            }
        }
    }

    private static void tar(Path a, Out o) throws Exception {
        InputStream in = new BufferedInputStream(Files.newInputStream(a));
        try (in) {
            InputStream s = in;
            try { s = new BufferedInputStream(new CompressorStreamFactory(true).createCompressorInputStream(in)); } catch (org.apache.commons.compress.compressors.CompressorException e) { /* a plain tar */ }
            s.mark(1024);
            byte[] h = s.readNBytes(512);
            s.reset();
            if (h.length < 512 || h[257] != 'u' || h[258] != 's') { // one squeezed file, not an archive
                String n = a.getFileName().toString().replaceAll("(?i)\\.(gz|bz2|xz)$", "");
                Path to = o.place(n);
                if (to != null) try (OutputStream out = o.open(to)) { s.transferTo(out); }
                return;
            }
            TarArchiveInputStream t = new TarArchiveInputStream(s);
            for (ArchiveEntry e; (e = t.getNextEntry()) != null; ) {
                if (e.isDirectory() || !want(e.getName(), e.getSize()) || e instanceof org.apache.commons.compress.archivers.tar.TarArchiveEntry x && !x.isFile()) continue;
                Path to = o.place(e.getName());
                if (to != null) try (OutputStream out = o.open(to)) { t.transferTo(out); }
            }
        }
    }
    private Unpack() {}
}
