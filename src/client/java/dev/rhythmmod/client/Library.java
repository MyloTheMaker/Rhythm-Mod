package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Charter;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Song;
import dev.rhythmmod.song.Store;
import dev.rhythmmod.song.imports.Bundle;
import dev.rhythmmod.song.imports.Draft;
import dev.rhythmmod.song.imports.Importer;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/** The songs on this computer: the ones that come with the mod, imported ones, and ones other players sent. */
public final class Library {
    /** folder = null for songs inside the mod */
    public record Entry(Song song, Path folder, boolean guest) {}
    private static final Map<String, Entry> ALL = new LinkedHashMap<>();
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "Rhythm Mod songs"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY + 1); return t; });
    /** what importing has to say, newest last; screens show it */
    public static final ConcurrentLinkedQueue<String> NEWS = new ConcurrentLinkedQueue<>();
    public static volatile int busy, version;
    public static volatile String newest = "";

    public static Path songs() { return Config.dir().resolve("songs"); }
    static Path guests() { return Config.dir().resolve("received"); }
    static Path inbox() { return Config.dir().resolve("import"); }

    public static synchronized List<Entry> all() { return ALL.values().stream().filter(e -> !e.guest).toList(); }
    /** songs made or changed in the chart editor say this is where they're from */
    static final String MINE = "Made in the chart editor";
    /** what the editor is trying out */
    static Entry testing;
    interface Then<T> { void go(T t, String problem); }
    /** Writes down a song from the editor. */
    static void keep(Song s, Path from, boolean replace, com.google.gson.JsonObject level, Then<Entry> then) {
        String was = s.id;
        WORK.execute(() -> {
            Entry e = null;
            String err = null;
            try { Path p = Store.keep(s, from, songs(), replace, level); e = new Entry(Store.load(p), p, false); synchronized (Library.class) { if (replace) ALL.remove(was); } put(e); newest = e.song.id; } catch (Exception x) { RhythmMod.LOG.warn("Saving {}", s.title, x); err = x.getMessage() == null ? x.toString() : x.getMessage(); }
            Entry o = e;
            String m = err;
            net.minecraft.client.Minecraft.getInstance().execute(() -> then.go(o, m));
        });
    }
    static void share(Entry e, Then<Path> then) { WORK.execute(() -> { Path p = null; String err = null; try { p = Store.share(e.folder, Config.dir().resolve("shared")); } catch (Exception x) { err = String.valueOf(x.getMessage()); } Path o = p; String m = err; net.minecraft.client.Minecraft.getInstance().execute(() -> then.go(o, m)); }); }
    public static synchronized Entry get(String id) { return EditorScreen.ID.equals(id) ? testing : Tutorial.ID.equals(id) ? Tutorial.entry() : ALL.get(id); }
    private static synchronized void put(Entry e) { Entry o = ALL.get(e.song.id); if (o == null || o.guest) ALL.put(e.song.id, e); version++; }
    public static synchronized void remove(Entry e) { if (e.folder == null) return; ALL.remove(e.song.id); version++; WORK.execute(() -> Store.delete(e.folder)); }

    private static void news(String s) { NEWS.add(s); while (NEWS.size() > 5) NEWS.poll(); RhythmMod.LOG.info(s); }

    public static void start() {
        run(() -> {
            for (String n : RhythmMod.lines("/assets/rhythmmod/songs/list.txt")) try (InputStream in = Library.class.getResourceAsStream("/assets/rhythmmod/songs/" + n + ".json")) {
                byte[] d = in.readAllBytes();
                Song s = Song.fromJson(new String(d, StandardCharsets.UTF_8));
                s.id = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(d));
                put(new Entry(s, null, false));
            } catch (Exception e) { RhythmMod.LOG.error("A song in the mod is broken: {}", n, e); }
            Files.createDirectories(songs());
            Files.createDirectories(inbox());
            Path help = inbox().resolve("Put songs here.txt");
            if (!Files.exists(help)) Files.writeString(help, "Put songs in this folder (or drop them onto the song menu) and open the menu in the game: they are imported by themselves.\n\n"
                + "Works with zips, 7z, rar and folders of: Friday Night Funkin' (whole week mods too), Deltarune, osu!, StepMania, DWI, Clone Hero (also .sng), Quaver, Malody, Beat Saber,\nBMS, DTXMania, Taiko, Pump It Up, K-Shoot Mania, Arcaea, Phigros, Chunithm/Sekai (.sus), A Dance of Fire and Ice, Trombone Champ, UltraStar,\nMIDI, sheet music (.musicxml, .mxl, .abc), LMMS, BeepBox, Note Block Studio, and any audio file (it gets a chart made for it).\n");
            for (Path p : Store.folders(songs())) load(p, false);
            for (Path p : Store.folders(guests())) load(p, true);
            scan();
        });
    }
    private static void load(Path p, boolean guest) { try { put(new Entry(Store.load(p), p, guest)); } catch (Exception e) { RhythmMod.LOG.warn("Skipped the song in {}: {}", p.getFileName(), e.toString()); } }

    private interface Job { void run() throws Exception; }
    private static void run(Job j) { busy++; WORK.execute(() -> { try { j.run(); } catch (Throwable e) { RhythmMod.LOG.error("Song library", e); news("Something went wrong: " + (e.getMessage() == null ? e.toString() : e.getMessage())); } finally { busy--; } }); }

    /** Imports whatever was put into the import folder. */
    public static void check() { run(Library::scan); }
    private static void scan() throws Exception {
        List<Path> l;
        try (Stream<Path> s = Files.list(inbox())) { l = s.filter(p -> !p.getFileName().toString().equals("Put songs here.txt") && !p.getFileName().toString().startsWith(".") && !p.getFileName().toString().equals("done")).toList(); }
        if (l.isEmpty()) return;
        // Archives and folders are read one by one. Loose files are read together, because charts need the audio lying beside them,
        // and so is everything when somebody put the insides of an FNF mod here.
        boolean guts = l.stream().filter(p -> Files.isDirectory(p) && p.getFileName().toString().toLowerCase().matches("data|songs|assets|weeks|charts|mods|mus|songcharts")).count() > 0;
        List<Path> ok = new java.util.ArrayList<>(), loose = new java.util.ArrayList<>();
        for (Path p : l) if (!guts && (Files.isDirectory(p) || Bundle.kind(p) != null)) { if (bring(p)) ok.add(p); } else loose.add(p);
        if (!loose.isEmpty()) { java.util.Set<String> names = new java.util.HashSet<>(); for (Path p : loose) names.add(p.getFileName().toString()); if (bring(inbox(), n -> !names.contains(n.contains("/") ? n.substring(0, n.indexOf('/')) : n))) ok.addAll(loose); }
        Path done = inbox().resolve("done");
        Files.createDirectories(done);
        for (Path p : ok) { Path to = done.resolve(p.getFileName()); for (int k = 2; Files.exists(to); k++) to = done.resolve(k + " " + p.getFileName()); Files.move(p, to); }
    }

    public static void add(List<Path> files) {
        run(() -> {
            // several files dropped at once: a chart and its music belong together, so leave audio out when charts are there
            boolean charts = files.stream().anyMatch(p -> !Bundle.audio(p.getFileName().toString()));
            for (Path p : files) if (!charts || !Bundle.audio(p.getFileName().toString())) bring(p);
        });
    }

    private static boolean bring(Path p) { return bring(p, n -> false); }
    private static boolean bring(Path p, java.util.function.Predicate<String> skip) {
        String name = p.getFileName().toString();
        int n = 0;
        Bundle b = null;
        try {
            b = Bundle.open(p, skip);
            Importer.Result r = Importer.read(b);
            for (String s : r.problems) news("Skipped " + s);
            for (Draft d : r.songs) {
                for (String s : d.notes) news(s);
                if (r.songs.size() > 8 && n % 5 == 0) news("Importing " + name + ": " + n + " of " + r.songs.size());
                try {
                if (!d.clips.isEmpty()) mix(d, b);
                if (d.song.stems.isEmpty() && d.song.synth.isEmpty()) continue; // silent songs are no fun; the note above says what's missing
                Path f = Store.save(d, b, songs(), Pcm::convert);
                load(f, false);
                news("Imported " + d.song.title + " (" + d.song.source + ")");
                if (n++ == 0) newest = Store.id(f);
                } catch (Exception e) { RhythmMod.LOG.warn("Import of {}", d.song.title, e); news(d.song.title + ": " + (e.getMessage() == null ? e.toString() : e.getMessage())); }
            }
            if (n > 8) news("Imported " + n + " songs from " + name);
            for (String a : r.looseAudio) {
                try {
                news("Listening to " + Bundle.base(a) + "...");
                byte[] raw = b.bytes(a);
                Draft d = new Draft("Audio file");
                String t = Bundle.stem(Bundle.base(a)).replace('_', ' ').trim();
                int dash = t.indexOf(" - ");
                d.song.title = dash > 0 ? t.substring(dash + 3) : t;
                d.song.artist = dash > 0 ? t.substring(0, dash).replaceFirst("^\\d+\\.? ", "") : "";
                String use = a;
                if (!Store.plays(a)) { raw = Pcm.convert(Bundle.base(a), raw); use = Bundle.stem(a) + ".converted.ogg"; b.add(use, raw); }
                Pcm pcm = Pcm.read(use, raw);
                Charter.fromAudio(d.song, pcm.mono(), pcm.rate());
                d.stem(use, null);
                String lrc = Bundle.stem(a) + ".lrc";
                if (b.has(lrc)) dev.rhythmmod.song.imports.Words.lrc(d.song, b.text(lrc));
                if (r.looseAudio.size() > 1 && !b.name.equals("import")) { d.song.pack = b.name; d.song.order = n; }
                if (!d.song.tidy()) { news("Couldn't find a beat in " + Bundle.base(a)); continue; }
                Path f = Store.save(d, b, songs(), Pcm::convert);
                load(f, false);
                news("Made a chart for " + d.song.title + " (" + Math.round(d.song.timing.get(0)[1]) + " BPM)");
                if (n++ == 0) newest = Store.id(f);
                } catch (Exception e) { RhythmMod.LOG.warn("Import of {}", a, e); news(Bundle.base(a) + ": " + (e.getMessage() == null ? e.toString() : e.getMessage())); }
            }
            if (n == 0 && r.problems.isEmpty() && r.songs.isEmpty()) news("No songs found in " + name);
        } catch (Throwable e) { RhythmMod.LOG.warn("Import of {}", name, e); news(name + ": " + (e.getMessage() == null ? e.toString() : e.getMessage())); }
        finally { if (b != null) b.close(); }
        return n > 0;
    }
    /** Puts the hundreds of little sounds of a BMS or DTX song together into one recording. */
    private static void mix(Draft d, Bundle b) throws Exception {
        news("Putting the sounds of " + d.song.title + " together...");
        Map<String, Pcm> had = new java.util.HashMap<>();
        double end = 0;
        for (Draft.Clip c : d.clips) if (!had.containsKey(c.file())) { Pcm p = null; try { byte[] raw = b.bytes(c.file()); p = Pcm.read(c.file(), Store.plays(c.file()) ? raw : Pcm.convert(Bundle.base(c.file()), raw)); } catch (java.io.IOException e) { RhythmMod.LOG.warn("Skipped the sound {}: {}", c.file(), e.toString()); } had.put(c.file(), p); }
        for (Draft.Clip c : d.clips) { Pcm p = had.get(c.file()); if (p != null) end = Math.max(end, c.time() + (c.length() > 0 ? Math.min(c.length(), p.ms()) : p.ms())); }
        if (end <= 0) return;
        float[] out = new float[(int) (Math.min(end, 20 * 60000) * 44.1) * 2 + 2];
        for (Draft.Clip c : d.clips) {
            Pcm p = had.get(c.file());
            if (p == null) continue;
            int at = (int) (c.time() * 44.1), n = (int) ((c.length() > 0 ? Math.min(c.length(), p.ms()) : p.ms()) * 44.1), frames = p.data().length / p.channels();
            double step = p.rate() / 44100.0;
            for (int i = 0; i < n; i++) {
                int o = (at + i) * 2;
                double x = i * step;
                int k = (int) x;
                if (o < 0) continue;
                if (o + 1 >= out.length || k + 1 >= frames) break;
                float f = (float) (x - k);
                for (int ch = 0; ch < 2; ch++) { int s = p.channels() == 1 ? 0 : ch; out[o + ch] += p.data()[k * p.channels() + s] * (1 - f) + p.data()[(k + 1) * p.channels() + s] * f; }
            }
        }
        float top = 1;
        for (float v : out) top = Math.max(top, Math.abs(v));
        float k = Math.min(1, 32000 / top);
        java.nio.ByteBuffer w = java.nio.ByteBuffer.allocate(44 + out.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        w.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + out.length * 2).put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 2).putInt(44100).putInt(44100 * 4).putShort((short) 4).putShort((short) 16).put("data".getBytes(StandardCharsets.US_ASCII)).putInt(out.length * 2);
        for (float v : out) w.putShort((short) (v * k));
        byte[] raw = w.array();
        String name = "mixed/" + Integer.toHexString(System.identityHashCode(d)) + ".wav";
        try { raw = Pcm.convert("mix.wav", raw); name = name.replace(".wav", ".ogg"); } catch (java.io.IOException e) { /* no ffmpeg: a big file is fine too */ }
        b.add(name, raw);
        d.stem(name, null);
    }

    /** A file from one of the song sites: imported, then thrown away. */
    static void downloaded(Path p, Runnable then) { run(() -> { try { bring(p); } finally { Files.deleteIfExists(p); net.minecraft.client.Minecraft.getInstance().execute(then); } }); }
    static Path downloads() { return Config.dir().resolve("downloads"); }

    /** A song from another player. */
    static void receive(String id, byte[] zip, Runnable then) {
        run(() -> { load(Store.unpack(zip, guests(), id), true); if (get(id) == null) throw new java.io.IOException("the song couldn't be read"); net.minecraft.client.Minecraft.getInstance().execute(then); });
    }

    /** What others need to know about a song to pick a part before they have it. */
    public static CompoundTag about(Song s) {
        CompoundTag t = new CompoundTag(), ds = new CompoundTag();
        t.putString("title", cut(s.title)); t.putString("artist", cut(s.artist));
        t.putDouble("length", s.length);
        t.putDouble("bpm", s.bpmAt(0));
        int n = 0;
        for (Map.Entry<String, Chart> c : s.charts.entrySet()) {
            if (n++ > 30) break;
            ListTag l = new ListTag();
            for (Part p : c.getValue().parts.values()) { CompoundTag x = new CompoundTag(); x.putString("id", p.id); x.putString("name", cut(p.name)); x.putString("instrument", p.instrument); x.putInt("lanes", p.lanes); x.putInt("notes", p.notes.size()); l.add(x); }
            CompoundTag d = new CompoundTag();
            d.put("parts", l);
            ds.put(c.getKey(), d);
        }
        t.put("diffs", ds);
        return t;
    }
    private static String cut(String s) { return s.length() > 80 ? s.substring(0, 80) : s; }
    private Library() {}
}
