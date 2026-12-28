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
    public static synchronized Entry get(String id) { return ALL.get(id); }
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
                + "Works with: Friday Night Funkin' charts and mod folders (.json, .fnfc), Deltarune charts (music_timing_*.txt, .neo), osu! (.osz), StepMania (.sm, .ssc),\nClone Hero (notes.chart, notes.mid), Quaver (.qp), Malody (.mcz), Beat Saber (.zip), MIDI (.mid), Note Block Studio (.nbs),\nany audio file (it gets a chart made for it), and zips or folders with any of these.\n");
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
        // charts need the audio lying beside them, so loose files are read as one folder
        boolean ok = bring(inbox());
        Path done = inbox().resolve("done");
        Files.createDirectories(done);
        if (ok) for (Path p : l) { Path to = done.resolve(p.getFileName()); for (int k = 2; Files.exists(to); k++) to = done.resolve(k + " " + p.getFileName()); Files.move(p, to); }
    }

    public static void add(List<Path> files) {
        run(() -> {
            // several files dropped at once: a chart and its music belong together, so leave audio out when charts are there
            boolean charts = files.stream().anyMatch(p -> !Bundle.audio(p.getFileName().toString()));
            for (Path p : files) if (!charts || !Bundle.audio(p.getFileName().toString())) bring(p);
        });
    }

    private static boolean bring(Path p) {
        String name = p.getFileName().toString();
        int n = 0;
        try {
            Bundle b = Bundle.open(p);
            if (p.equals(inbox())) { // archives lying in here are opened one by one, the rest is read as one folder
                b.drop(r -> r.toLowerCase().startsWith("done/") || r.equals("Put songs here.txt"));
                for (String r : b.names()) if (Bundle.dir(r).isEmpty() && zip(p.resolve(r))) { if (bring(p.resolve(r))) n++; b.drop(r::equals); }
            }
            Importer.Result r = Importer.read(b);
            for (String s : r.problems) news("Skipped " + s);
            for (Draft d : r.songs) {
                for (String s : d.notes) news(s);
                if (d.song.stems.isEmpty() && d.song.synth.isEmpty()) continue; // silent songs are no fun; the note above says what's missing
                Path f = Store.save(d, b, songs(), Pcm::convert);
                load(f, false);
                news("Imported " + d.song.title + " (" + d.song.source + ")");
                newest = Store.id(f);
                n++;
            }
            for (String a : r.looseAudio) {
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
                if (!d.song.tidy()) { news("Couldn't find a beat in " + Bundle.base(a)); continue; }
                Path f = Store.save(d, b, songs(), Pcm::convert);
                load(f, false);
                news("Made a chart for " + d.song.title + " (" + Math.round(d.song.timing.get(0)[1]) + " BPM)");
                newest = Store.id(f);
                n++;
            }
            if (n == 0 && r.problems.isEmpty() && r.songs.isEmpty()) news("No songs found in " + name);
        } catch (Throwable e) { RhythmMod.LOG.warn("Import of {}", name, e); news(name + ": " + (e.getMessage() == null ? e.toString() : e.getMessage())); }
        return n > 0;
    }
    private static boolean zip(Path p) throws java.io.IOException { try (InputStream in = Files.newInputStream(p)) { byte[] h = in.readNBytes(4); return h.length == 4 && h[0] == 'P' && h[1] == 'K' && h[2] == 3; } }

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
