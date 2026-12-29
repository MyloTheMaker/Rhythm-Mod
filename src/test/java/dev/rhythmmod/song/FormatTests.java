package dev.rhythmmod.song;

import static dev.rhythmmod.song.SongTests.notes;
import static dev.rhythmmod.song.SongTests.ok;
import static dev.rhythmmod.song.SongTests.one;
import static dev.rhythmmod.song.SongTests.same;

import dev.rhythmmod.song.imports.Bundle;
import dev.rhythmmod.song.imports.Draft;
import dev.rhythmmod.song.imports.Importer;
import dev.rhythmmod.song.imports.Words;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** The second batch of formats, and archives. */
final class FormatTests {
    private static Bundle of(String name, String... files) { Bundle b = new Bundle(name); for (int i = 0; i < files.length; i += 2) b.add(files[i], files[i + 1]); return b; }
    static byte[] zip(Object... files) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(o)) { for (int i = 0; i < files.length; i += 2) { z.putNextEntry(new ZipEntry((String) files[i])); z.write(files[i + 1] instanceof byte[] b ? b : ((String) files[i + 1]).getBytes(StandardCharsets.UTF_8)); } }
        return o.toByteArray();
    }
    private static String fnf(String song) { return "{\"song\":{\"song\":\"" + song + "\",\"bpm\":150,\"speed\":2,\"notes\":[{\"mustHitSection\":true,\"sectionNotes\":[[0,0,0],[400,5,0]]}]}}"; }

    static void all() throws Exception { weeks(); archives(); bms(); arcade(); scores(); words(); MoreTests.all(); LoreTests.all(); }

    static void weeks() throws Exception {
        Path dir = Files.createTempDirectory("weeks");
        Path f = dir.resolve("Cool Mod.zip");
        Files.write(f, zip("cool mod/pack.json", "{\"name\":\"The Cool Mod\"}", "cool mod/weeks/weekList.txt", "coolA\ncoolB\n",
            "cool mod/weeks/coolB.json", "{\"songs\":[[\"Third\",\"dad\",[1,2,3]]],\"weekName\":\"Week B\",\"storyName\":\"\"}", "cool mod/weeks/coolA.json", "{\"songs\":[[\"Second One\",\"dad\",[1,2,3]],[\"First\",\"dad\",[1,2,3]]],\"weekName\":\"Week A\",\"storyName\":\"The start\"}",
            "cool mod/data/second-one/second-one-hard.json", fnf("Second-One"), "cool mod/data/second-one/second-one.json", fnf("Second-One"), "cool mod/data/first/first.json", fnf("First"), "cool mod/data/third/third.json", fnf("Third"), "cool mod/data/bonus/bonus-insane.json", fnf("Bonus"),
            "cool mod/songs/second-one/Inst.ogg", "x", "cool mod/songs/second-one/Voices.ogg", "x", "cool mod/songs/first/Inst.ogg", "x", "cool mod/songs/third/Inst.ogg", "x", "cool mod/songs/bonus/Inst.ogg", "x",
            "cool mod/images/big.png", new byte[200000], "cool mod/characters/dad.json", "{\"animations\":[]}", "__MACOSX/cool mod/._x.json", "junk"));
        try (Bundle b = Bundle.open(f)) {
            Importer.Result r = Importer.read(b);
            ok(r.songs.size() == 4 && r.problems.isEmpty(), "week mod: " + r.songs.size() + " songs " + r.problems);
            Map<String, String> got = new TreeMap<>();
            for (Draft d : r.songs) got.put(String.format("%06d", d.song.order), d.song.pack + ": " + d.song.title + " " + d.song.charts.keySet() + " " + d.song.stems.size());
            ok(got.values().toString().equals("[The Cool Mod / Week A: The Start: Second One [normal, hard] 2, The Cool Mod / Week A: The Start: First [normal] 1, The Cool Mod / Week B: Third [normal] 1, The Cool Mod / Freeplay: Bonus [insane] 1]"), "weeks in order: " + got.values());
            for (Draft d : r.songs) ok(!d.song.stems.isEmpty() && d.song.stems.get(0).file.toLowerCase().contains("songs/" + d.song.title.toLowerCase().replace(' ', '-') + "/"), "right music for " + d.song.title);
        }
        Bundle b = of("vs", "_polymod_meta.json", "{\"title\":\"New Mod\"}", "data/levels/lv.json", "{\"name\":\"Big Week\",\"songs\":[\"zeta\",\"alpha\"]}", "data/songs/alpha/alpha-chart.json", "{\"scrollSpeed\":{\"default\":1},\"notes\":{\"hard\":[{\"t\":0,\"d\":0}]}}", "data/songs/alpha/alpha-metadata.json", "{\"songName\":\"Alpha!\",\"timeChanges\":[{\"t\":0,\"bpm\":100}]}",
            "data/songs/zeta/zeta-chart.json", "{\"scrollSpeed\":{\"default\":1},\"notes\":{\"hard\":[{\"t\":0,\"d\":0}]}}", "data/songs/zeta/zeta-metadata.json", "{\"songName\":\"Zeta\",\"timeChanges\":[{\"t\":0,\"bpm\":100}]}", "songs/alpha/Inst.ogg", "x", "songs/zeta/Inst.ogg", "x");
        Importer.Result r = Importer.read(b);
        ok(r.songs.size() == 2 && r.songs.stream().allMatch(d -> d.song.pack.equals("New Mod / Big Week") && d.song.stems.size() == 1) && r.songs.stream().filter(d -> d.song.title.equals("Zeta")).allMatch(d -> d.song.order == 0), "base game levels");
        r = Importer.read(of("old", "assets/data/freeplaySonglist.txt", "Tut:gf:0\nRap-Song:dad:3\n", "assets/data/rap-song/rap-song.json", fnf("Rap-Song"), "assets/data/tut/tut.json", fnf("Tut"), "assets/songs/rap-song/Inst.ogg", "x", "assets/songs/tut/Inst.ogg", "x"));
        ok(r.songs.stream().map(d -> d.song.pack).sorted().toList().equals(List.of("old / Tutorial", "old / Week 3")), "old engine weeks");
        r = Importer.read(of("cne", "data/weeks/weeks/w1.xml", "<!DOCTYPE x><week name=\"Hot Week\"><song>Ugh</song></week>", "songs/ugh/charts/hard.json", "{\"strumLines\":[{\"type\":1,\"notes\":[{\"time\":5,\"id\":1}]}]}", "songs/ugh/song/Inst.ogg", "x"));
        ok(r.songs.size() == 1 && r.songs.get(0).song.pack.equals("cne / Hot Week"), "codename weeks");
        Store.delete(dir);
    }

    static byte[] sng(Map<String, byte[]> files) {
        ByteBuffer o = ByteBuffer.allocate(4000).order(ByteOrder.LITTLE_ENDIAN);
        byte[] key = new byte[16];
        for (int i = 0; i < 16; i++) key[i] = (byte) (i * 37 + 5);
        o.put("SNGPKG".getBytes()).putInt(1).put(key);
        o.putLong(8 + 4 + 4 + 4 + 5).putLong(1).putInt(4).put("name".getBytes()).putInt(5).put("Boxed".getBytes());
        int index = 8;
        for (var e : files.entrySet()) index += 1 + e.getKey().length() + 16;
        long at = o.position() + 8 + index + 8;
        o.putLong(index).putLong(files.size());
        long all = 0;
        for (var e : files.entrySet()) { o.put((byte) e.getKey().length()).put(e.getKey().getBytes()).putLong(e.getValue().length).putLong(at + all); all += e.getValue().length; }
        o.putLong(all);
        for (byte[] d : files.values()) for (int i = 0; i < d.length; i++) o.put((byte) (d[i] ^ key[i % 16] ^ i));
        return java.util.Arrays.copyOf(o.array(), o.position());
    }

    static void archives() throws Exception {
        Path dir = Files.createTempDirectory("packs");
        String osu = "[General]\nAudioFilename: a.mp3\nMode: 3\n[Metadata]\nTitle:%s\n[Difficulty]\nCircleSize:4\n[TimingPoints]\n0,500\n[HitObjects]\n64,192,100,1,0\n";
        byte[] sng = sng(new java.util.LinkedHashMap<>(Map.of("notes.chart", "[Song]\n{\nResolution = 192\n}\n[SyncTrack]\n{\n0 = B 120000\n}\n[ExpertSingle]\n{\n192 = N 2 0\n}\n".getBytes(), "song.opus", new byte[]{1, 2, 3})));
        Files.write(dir.resolve("everything.zip"), zip("maps/one.osz", zip("m.osu", osu.formatted("One"), "a.mp3", "x"), "maps/two.osz", zip("m.osu", osu.formatted("Two"), "a.mp3", "x"), "hero/box.sng", sng, "midi/x.mid", SongTests.midiFile(), "broken.zip", "PK\u0003\u0004 nope", "readme.txt", "hi"));
        Bundle b = Bundle.open(dir.resolve("everything.zip"));
        Importer.Result r = Importer.read(b);
        List<String> t = r.songs.stream().map(d -> d.song.title).sorted().toList();
        ok(t.equals(List.of("Boxed", "One", "Two", "X")), "archives in an archive: " + t + r.problems);
        ok(r.songs.stream().allMatch(d -> d.song.pack.equals("everything")), "kept together");
        ok(r.songs.stream().filter(d -> d.song.title.equals("One")).allMatch(d -> d.song.stems.get(0).file.equals("maps/one.osz/a.mp3")), "each with its own music");
        ok(r.problems.size() == 1 && r.problems.get(0).startsWith("broken.zip"), "a broken one is only reported: " + r.problems);
        for (Draft d : r.songs) if (d.song.title.equals("Boxed")) { ok(java.util.Arrays.equals(b.bytes(d.song.stems.get(0).file), new byte[]{1, 2, 3}), "sng unscrambled"); Path p = Store.save(d, b, dir.resolve("songs"), (n, x) -> x); ok(Store.load(p).pack.equals("everything"), "pack is saved"); }
        b.close();
        Files.write(dir.resolve("plain.sng"), sng);
        try (Bundle s = Bundle.open(dir.resolve("plain.sng"))) { Draft d = one(s); ok(d != null && d.song.title.equals("Boxed") && d.song.pack.isEmpty(), "a lone sng"); }
        Files.createDirectories(dir.resolve("folder/done"));
        Files.write(dir.resolve("folder/a.osz"), zip("m.osu", osu.formatted("A"), "a.mp3", "x"));
        Files.write(dir.resolve("folder/done/b.osz"), zip("m.osu", osu.formatted("B"), "a.mp3", "x"));
        try (Bundle s = Bundle.open(dir.resolve("folder"), n -> n.startsWith("done/"))) { ok(one(s) != null, "folder with archives, skipping what's done"); }
        Files.write(dir.resolve("x.7z"), new byte[]{'7', 'z', (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C, 0, 4});
        Bundle.Unpacker was = Bundle.unpacker;
        Bundle.unpacker = (a, to) -> { Files.createDirectories(to.resolve("in")); Files.writeString(to.resolve("in/m.osu"), osu.formatted("Seven")); Files.writeString(to.resolve("in/a.mp3"), "x"); };
        try (Bundle s = Bundle.open(dir.resolve("x.7z"))) { Draft d = one(s); ok(d != null && d.song.title.equals("Seven"), "7z through the unpacker"); }
        Bundle.unpacker = was;
        Store.delete(dir);
    }

    static void bms() {
        Draft d = one(of("b", "s_n.bms", "#TITLE Beat [7KEYS ANOTHER]\n#ARTIST Q\n#BPM 120\n#PLAYLEVEL 5\n#DIFFICULTY 4\n#WAV01 kick.wav\n#WAV02 lead.wav\n#BPM01 240\n#00101:01\n#00111:0100\n#00119:0001\n#00116:01\n#00102:0.5\n#00251:0200\n#00351:02\n#00308:01\n#00411:01\n", "kick.ogg", "x", "lead.wav", "x"));
        if (d != null) {
            Part p = d.song.charts.get("another 5").parts.get("main");
            ok(d.song.title.equals("Beat"), "bms title " + d.song.title);
            ok(p.lanes == 4 && p.notes.get(0).time() == 2000 && p.notes.stream().map(Note::lane).distinct().count() == 3, "bms lanes " + p.lanes + p.notes);
            same(p.notes.get(2).time(), 2500, "bms short bar");
            Note h = p.notes.stream().filter(x -> x.length() > 0).findFirst().orElse(new Note(0, 0, 0, 0));
            same(h.time(), 3000, "bms hold"); same(h.length(), 2000, "bms hold length");
            same(p.notes.get(p.notes.size() - 1).time(), 6000, "bms tempo change");
            ok(d.clips.size() == 6 && d.clips.stream().anyMatch(c -> c.file().equals("kick.ogg")), "bms sounds " + d.clips);
        }
        d = one(of("dt", "a.dtx", "#TITLE: Rock\n#ARTIST: R\n#BPM: 100\n#DLEVEL: 45\n#WAV01: bgm.ogg\n#WAV02: snare.ogg\n#00001: 01\n#00012: 0002\n#00013: 02020202\n", "bgm.ogg", "x", "snare.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "level 45", "main"); ok(d.song.title.equals("Rock") && n.size() == 5 && d.clips.size() == 6, "dtx " + n); same(n.get(1).time(), 600, "dtx time"); }
        d = one(of("bj", "a.bmson", "{\"info\":{\"title\":\"Son\",\"init_bpm\":120,\"resolution\":240,\"chart_name\":\"HARD\"},\"sound_channels\":[{\"name\":\"a.ogg\",\"notes\":[{\"x\":1,\"y\":0,\"l\":0,\"c\":false},{\"x\":3,\"y\":240,\"l\":240,\"c\":true},{\"x\":0,\"y\":480,\"l\":0,\"c\":false}]}]}", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "HARD", "main"); ok(n.size() == 2 && n.get(1).lane() == 2 && d.clips.size() == 2, "bmson " + n + d.clips); same(n.get(1).length(), 500, "bmson hold"); same(d.clips.get(0).length(), 1000, "bmson slice"); }
    }

    static void arcade() {
        Draft d = one(of("t", "a.tja", "TITLE:Don\nSUBTITLE:--Ka\nBPM:120\nWAVE:a.ogg\nOFFSET:-1\n\nCOURSE:Oni\nLEVEL:8\n#START\n1020,\n#BPMCHANGE 240\n5008,\n#MEASURE 2/4\n3,\n1,\n#END\n\nCOURSE:Easy\n#START\n1,\n#END\n", "a.ogg", "x"));
        if (d != null) {
            List<Note> n = notes(d, "oni", "main");
            ok(d.song.title.equals("Don") && d.song.artist.equals("Ka") && n.size() == 6, "tja " + n);
            same(n.get(0).time(), 1000, "tja offset"); same(n.get(1).time(), 2000, "tja time"); same(n.get(2).time(), 3000, "tja roll"); same(n.get(2).length(), 750, "tja roll length"); same(n.get(3).time(), 4000, "tja measure"); same(n.get(5).time(), 4500, "tja half measure");
        }
        d = one(of("d", "a.dwi", "#TITLE:Dance;\n#GAP:100;\n#BPM:120;\n#FILE:a.mp3;\n#SINGLE:BASIC:2:4060(28)7!70;\n", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "basic", "main"); same(n.get(1).time(), 600, "dwi"); ok(n.get(0).lane() == 0 && n.get(1).lane() == 3 && n.stream().filter(x -> x.lane() == 1).count() == 1, "dwi arrows " + n); }
        d = one(of("u", "Tune S15.ucs", ":Format=1\n:Mode=Single\n:BPM=120\n:Delay=250\n:Beat=4\n:Split=2\nX...X\n.M...\n.H...\n.W...\n", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "single", "main"); same(n.get(0).time(), 250, "ucs"); same(n.get(2).length(), 500, "ucs hold"); ok(d.song.charts.get("single").parts.get("main").lanes == 5, "ucs lanes"); }
        d = one(of("k", "a.ksh", "title=Laser\nartist=V\nm=a.ogg\nt=120\no=0\ndifficulty=extended\nlevel=16\n--\n1000|00|--\n0000|20|--\n0200|01|--\n0200|00|--\n--\n0000|00|--\n--\n", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "extended 16", "main"); ok(n.size() == 4 && n.get(0).lane() == 1 && n.get(1).lane() == 0, "ksh " + n); same(n.get(1).time(), 500, "ksh time"); ok(n.stream().anyMatch(x -> x.lane() == 2 && x.length() == 1000) && n.stream().anyMatch(x -> x.lane() == 5 && x.length() == 500), "ksh holds"); }
        d = one(of("arc", "mysong/2.aff", "AudioOffset:-100\n-\ntiming(0,180.00,4.00);\n(1000,2);\nhold(2000,2500,4);\narc(3000,4000,0.00,1.00,s,1.00,1.00,0,none,true)[arctap(3000),arctap(4000)];\n", "mysong/base.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "future", "main"); ok(n.size() == 4 && n.get(0).lane() == 1 && n.get(2).lane() == 1 && n.get(3).lane() == 3 && d.song.title.equals("Mysong"), "arcaea " + n); same(n.get(0).time(), 900, "arcaea offset"); same(n.get(1).length(), 500, "arcaea hold"); }
        d = one(of("s", "a.sus", "#TITLE \"Chu\"\n#ARTIST \"N\"\n#DIFFICULTY 3\n#WAVE \"a.mp3\"\n#WAVEOFFSET 0.5\n#REQUEST \"ticks_per_beat 480\"\n#00002: 4\n#BPM01: 120\n#00008: 01\n#00110: 14001400\n#00138a: 14002400\n", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "expert", "main"); same(n.get(0).time(), 1500, "sus"); ok(n.stream().anyMatch(x -> x.length() == 1000), "sus hold " + n); }
        d = one(of("ad", "main.adofai", "{\"angleData\":[0,0,90,90,999,0],\"settings\":{\"song\":\"<b>Fire</b>\",\"artist\":\"I\",\"songFilename\":\"a.ogg\",\"bpm\":120,\"offset\":100,\"pitch\":100,},\"actions\":[{\"floor\":3,\"eventType\":\"SetSpeed\",\"speedType\":\"Multiplier\",\"bpmMultiplier\":2,\"beatsPerMinute\":100},]}", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "original", "player"); ok(d.song.title.equals("Fire") && n.size() == 5, "adofai " + n); same(n.get(2).time() - n.get(1).time(), 250, "a square turn is half a beat"); }
        d = one(of("ph", "x/chart.json", "{\"formatVersion\":3,\"offset\":0.1,\"judgeLineList\":[{\"bpm\":120,\"notesAbove\":[{\"type\":1,\"time\":32,\"positionX\":-8,\"holdTime\":0},{\"type\":3,\"time\":64,\"positionX\":5,\"holdTime\":32}],\"notesBelow\":[]}]}", "x/info.txt", "#\nName: Gros\nSong: a.ogg\nLevel: IN Lv.15\nComposer: Z\n", "x/a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "IN Lv.15", "main"); same(n.get(0).time(), 600, "phigros"); same(n.get(1).length(), 500, "phigros hold"); ok(n.get(0).lane() == 0 && n.get(1).lane() == 3 && d.song.artist.equals("Z"), "phigros lanes " + n); }
        d = one(of("rpe", "c.json", "{\"BPMList\":[{\"bpm\":120,\"startTime\":[0,0,1]}],\"META\":{\"name\":\"Edit\",\"song\":\"a.ogg\",\"offset\":0,\"level\":\"AT\"},\"judgeLineList\":[{\"notes\":[{\"type\":2,\"startTime\":[1,1,2],\"endTime\":[3,1,2],\"positionX\":600,\"isFake\":0}]}]}", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "AT", "main"); same(n.get(0).time(), 750, "re:phiedit"); same(n.get(0).length(), 1000, "re:phiedit hold"); }
        StringBuilder toots = new StringBuilder();
        for (int i = 0; i < 20; i++) toots.append(i > 0 ? "," : "").append("[").append(i * 2).append(",1.5,").append(i % 3 * 27.5).append(",0,0]");
        d = one(of("tb", "song.tmb", "{\"name\":\"Toot\",\"author\":\"T\",\"tempo\":120,\"notes\":[" + toots + "],\"lyrics\":[{\"text\":\"doot\",\"bar\":2}]}", "song.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "expert", "trombone"); same(n.get(1).time(), 1000, "trombone champ"); ok(n.get(1).pitch() == 62 && n.get(0).length() > 400 && d.song.lyricAt(1100).equals("doot"), "trombone champ slides " + n.get(1)); }
        d = one(of("ss", "map.txt", "12345,0|1|500,2|1|1000,1|0|1500,1|2|1600", "map.mp3", "x"));
        if (d != null) ok(notes(d, "normal", "main").size() == 4 && notes(d, "normal", "main").get(0).lane() == 3, "sound space " + notes(d, "normal", "main"));
    }

    static void scores() throws Exception {
        String bar = "<measure number=\"1\"><attributes><divisions>2</divisions></attributes><direction><sound tempo=\"120\"/></direction>%s</measure>";
        StringBuilder n = new StringBuilder();
        for (int i = 0; i < 8; i++) n.append("<note><pitch><step>").append("CDEFGABC".charAt(i)).append("</step><octave>4</octave></pitch><duration>1</duration></note>");
        String xml = "<?xml version=\"1.0\"?><!DOCTYPE score-partwise PUBLIC \"-//Recordare//DTD MusicXML 3.1 Partwise//EN\" \"http://www.musicxml.org/dtds/partwise.dtd\"><score-partwise><work><work-title>Sheet</work-title></work><part-list><score-part id=\"P1\"><part-name>Violin</part-name><midi-instrument id=\"i\"><midi-program>41</midi-program></midi-instrument></score-part></part-list><part id=\"P1\">"
            + bar.formatted(n) + "<measure><note><chord/><pitch><step>E</step><octave>4</octave></pitch><duration>4</duration></note><note><pitch><step>F</step><alter>1</alter><octave>5</octave></pitch><duration>8</duration><tie type=\"start\"/></note><barline><repeat direction=\"backward\"/></barline></measure></part></score-partwise>";
        Path dir = Files.createTempDirectory("mxl");
        Files.write(dir.resolve("a.mxl"), zip("META-INF/container.xml", "<container/>", "a.xml", xml));
        try (Bundle b = Bundle.open(dir.resolve("a.mxl"))) {
            Draft d = one(b);
            if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Sheet") && d.song.charts.get("expert").parts.get("violin").instrument.equals("violin") && s.size() == 20, "musicxml, repeated: " + s.size()); same(s.get(2)[0], 500, "musicxml time"); same(s.get(2)[2], 64, "musicxml pitch"); }
        }
        Store.delete(dir);
        Draft d = one(of("abc", "t.abc", "X:1\nT:Reel\nC:Trad\nM:4/4\nL:1/8\nQ:1/4=120\nK:G\n|:GABc d2F2|(3GAB c>d e4:|\n[CEG]4 z4|\n"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Reel") && s.size() == 6 * 2 + 6 * 2 + 3, "abc notes " + s.size()); same(s.get(1)[0], 250, "abc time"); same(s.get(5)[2], 66, "abc F is sharp in G"); same(s.get(7)[0] - s.get(6)[0], 500 / 3.0, "abc triplet"); same(s.get(10)[0] - s.get(9)[0], 375, "abc dotted"); same(s.get(12)[0], 4000, "abc repeat"); }
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        z.write(new byte[4]);
        StringBuilder l = new StringBuilder("<lmms-project><head bpm=\"150\"/><song><trackcontainer><track type=\"0\" name=\"Lead\"><instrumenttrack basenote=\"57\"/><pattern pos=\"192\">");
        for (int i = 0; i < 20; i++) l.append("<note pos=\"").append(i * 48).append("\" len=\"24\" key=\"").append(57 + i % 5).append("\" vol=\"100\"/>");
        l.append("</pattern></track></trackcontainer></song></lmms-project>");
        try (var o = new java.util.zip.DeflaterOutputStream(z)) { o.write(l.toString().getBytes()); }
        Bundle b = new Bundle("lm"); b.add("proj.mmpz", z.toByteArray());
        d = one(b);
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; same(s.get(0)[0], 1600, "lmms bar"); same(s.get(0)[2], 69, "lmms pitch"); }
        StringBuilder pn = new StringBuilder();
        for (int i = 0; i < 20; i++) pn.append(i > 0 ? "," : "").append("{\"pitches\":[").append(24 + i % 4).append("],\"points\":[{\"tick\":").append(i * 4).append("},{\"tick\":").append(i * 4 + 3).append("}]}");
        d = one(of("bb", "s.json", "{\"format\":\"BeepBox\",\"key\":\"D\",\"beatsPerMinute\":120,\"ticksPerBeat\":4,\"beatsPerBar\":20,\"channels\":[{\"type\":\"pitch\",\"patterns\":[{\"notes\":[" + pn + "]}],\"sequence\":[0,1]}]}"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; same(s.get(0)[0], 10000, "beepbox bar"); same(s.get(0)[2], 38, "beepbox pitch"); }
    }

    static void words() {
        Draft d = one(of("us", "song.txt", "#TITLE:Karaoke\n#ARTIST:P\n#MP3:a.mp3\n#BPM:300\n#GAP:1000\n: 0 8 0 Hel\n: 10 8 2 lo\n* 20 8 4  world\n- 32\n: 40 8 5 Next\n: 60 8 5  line\n: 80 8 5 a\n: 100 8 5 a\n: 120 8 5 a\n: 140 8 5 a\nE\n", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "expert", "singer"); same(n.get(1).time(), 1500, "ultrastar time"); ok(d.song.lyricAt(1200).equals("Hello world") && d.song.lyricAt(3100).startsWith("Next"), "ultrastar words " + d.song.lyricAt(1200) + "|" + d.song.lyricAt(3100)); }
        Song s = new Song();
        Words.lrc(s, "[ar:X]\n[offset:100]\n[00:10.50]One\n[00:20.00][00:30.00]Twice\n");
        ok(s.lyrics.size() == 3 && s.lyricAt(10450).equals("One") && s.lyricAt(29950).equals("Twice"), "lrc");
    }
    private FormatTests() {}
}
