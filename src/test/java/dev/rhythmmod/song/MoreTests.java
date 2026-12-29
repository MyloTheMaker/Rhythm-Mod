package dev.rhythmmod.song;

import static dev.rhythmmod.song.FormatTests.zip;
import static dev.rhythmmod.song.SongTests.notes;
import static dev.rhythmmod.song.SongTests.ok;
import static dev.rhythmmod.song.SongTests.one;
import static dev.rhythmmod.song.SongTests.same;

import dev.rhythmmod.song.imports.Bundle;
import dev.rhythmmod.song.imports.Draft;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** The third batch of formats. */
final class MoreTests {
    private static Bundle of(String name, Object... files) { Bundle b = new Bundle(name); for (int i = 0; i < files.length; i += 2) if (files[i + 1] instanceof byte[] d) b.add((String) files[i], d); else b.add((String) files[i], (String) files[i + 1]); return b; }
    private static Draft packed(String file, Object... files) throws Exception {
        Path dir = Files.createTempDirectory("more");
        Files.write(dir.resolve(file), zip(files));
        try (Bundle b = Bundle.open(dir.resolve(file))) { return one(b); } finally { Store.delete(dir); }
    }
    private static String many(int n, java.util.function.IntFunction<String> f) { StringBuilder s = new StringBuilder(); for (int i = 0; i < n; i++) s.append(f.apply(i)); return s.toString(); }

    static void all() throws Exception { games(); sheets(); tracker(); overdrive(); }

    static void overdrive() {
        Part p = new Part("main", "P", "piano");
        for (int i = 0; i < 100; i++) p.notes.add(new Note(i * 200, i % 4, 0, -1));
        Run r = new Run(p);
        for (int i = 0; i < 30; i++) r.hit(i, Run.Judge.SICK);
        ok(!r.boost(6000), "no overdrive before it's half full");
        for (int i = 30; i < 50; i++) r.hit(i, Run.Judge.SICK);
        ok(r.energy >= .5 && r.boost(9990) && r.energy == 0 && !r.boost(9995), "overdrive starts once");
        int was = r.score;
        r.hit(50, Run.Judge.SICK);
        ok(r.score - was == 2 * (350 + 50) && r.energy == 0, "everything counts double: " + (r.score - was));
        ok(r.boosting(12000) && !r.boosting(9990 + 16000), "and it ends");
    }


    static void games() throws Exception {
        Draft d = one(of("Mai", "maidata.txt", "&title=Round\n&artist=Z\n&first=1\n&lv_4=12\n&inote_4=(120){4}1,2/6,,4h[4:2],\n{8}8-1[4:1],7,\n||note\nE\n&inote_5=(120){4}18,E\n", "track.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "expert", "main"); ok(d.song.title.equals("Round") && n.size() == 6, "simai " + n); same(n.get(0).time(), 1000, "simai offset"); same(n.get(3).time(), 2500, "simai time"); same(n.get(3).length(), 1000, "simai hold"); same(n.get(5).time(), 3250, "simai split"); ok(n.get(0).lane() == 2 && d.song.charts.size() == 2, "simai ring"); }
        d = one(of("c", "music/0001_03.c2s", "VERSION\t1.08\nRESOLUTION\t384\nBPM\t0\t0\t120.000\nTAP\t0\t96\t0\t4\nHLD\t1\t0\t12\t4\t192\nSLD\t1\t192\t4\t4\t96\t8\t4\nAIR\t0\t96\t0\t4\tTAP\n", "music/a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "master", "main"); ok(n.size() == 3 && n.get(1).lane() == 3, "c2s " + n); same(n.get(0).time(), 500, "c2s time"); same(n.get(1).length(), 1000, "c2s hold"); }
        d = one(of("m", "a_03.ma2", "BPM\t0\t0\t150\nNMTAP\t0\t96\t0\nNMHLD\t1\t0\t4\t192\n", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "master", "main"); same(n.get(0).time(), 400, "ma2"); same(n.get(1).length(), 800, "ma2 hold"); }
        d = packed("z.cytoidlevel", "level.json", "{\"title\":\"Cy\",\"artist\":\"A\",\"music\":{\"path\":\"a.ogg\"},\"charts\":[{\"type\":\"hard\",\"path\":\"h.json\"}]}", "h.json", "{\"time_base\":480,\"tempo_list\":[{\"tick\":0,\"value\":500000}],\"page_list\":[{\"start_tick\":0,\"end_tick\":960}],\"note_list\":[{\"id\":0,\"type\":0,\"tick\":480,\"x\":0.1,\"hold_tick\":0},{\"id\":1,\"type\":1,\"tick\":960,\"x\":0.9,\"hold_tick\":480},{\"id\":2,\"type\":4,\"tick\":1000,\"x\":0.5}]}", "a.ogg", "x");
        if (d != null) { List<Note> n = notes(d, "hard", "main"); ok(d.song.title.equals("Cy") && n.size() == 2 && n.get(1).lane() == 3 && !d.song.stems.isEmpty(), "cytoid " + n); same(n.get(0).time(), 500, "cytoid time"); same(n.get(1).length(), 500, "cytoid hold"); }
        d = one(of("k", "a.kson", "{\"meta\":{\"title\":\"K\",\"artist\":\"S\",\"difficulty\":2},\"beat\":{\"bpm\":[[0,120]]},\"audio\":{\"bgm\":{\"filename\":\"a.ogg\",\"offset\":100}},\"note\":{\"bt\":[[240,[480,240]],[],[],[0]],\"fx\":[[[960,480]],[]]}}", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "extended", "main"); ok(n.size() == 4 && n.get(0).lane() == 4, "kson " + n); same(n.get(1).time(), 600, "kson time"); same(n.get(3).length(), 1000, "kson hold"); }
        d = packed("v.synth", "beatmap.meta.bin", "{\"Name\":\"VR\",\"Author\":\"B\",\"AudioName\":\"a.ogg\",\"BPM\":120,\"Track\":{\"Easy\":{},\"Hard\":{\"64\":[{\"Position\":[-0.8,0,20],\"Type\":0,\"Segments\":null}],\"128\":[{\"Position\":[0.8,0,40],\"Type\":1,\"Segments\":[[0,0,45],[0,0,50]]}]}}}", "a.ogg", "x");
        if (d != null) { List<Note> n = notes(d, "hard", "main"); same(n.get(0).time(), 1000, "synth riders"); same(n.get(1).length(), 500, "synth riders rail"); ok(n.get(0).lane() == 0 && n.get(1).lane() == 3, "synth riders lanes"); }
        byte[] mogg = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).putInt(10).putInt(12).putInt(0).put("OggS1234".getBytes()).array();
        d = packed("q.audica", "song.desc", "{\"title\":\"Shoot\",\"artist\":\"H\",\"tempo\":120,\"midiFile\":\"x.mid\"}", "expert.cues", "{\"cues\":[{\"tick\":480,\"tickLength\":120,\"pitch\":1,\"behavior\":0},{\"tick\":960,\"tickLength\":960,\"pitch\":23,\"behavior\":3},{\"tick\":1000,\"pitch\":4,\"behavior\":5}]}", "x.mogg", mogg);
        if (d != null) { List<Note> n = notes(d, "expert", "main"); ok(n.size() == 2 && n.get(1).lane() == 3 && d.song.stems.get(0).file.endsWith(".mogg.ogg"), "audica " + n); same(n.get(1).length(), 1000, "audica hold"); }
        byte[] id = "id".getBytes(), name = "Me - Map".getBytes();
        int head = 10 + 20 + 12 + 1 + 2 + 3 + 80 + 2 + 2 + 2 + 8 + 2 + 2 + 2;
        ByteBuffer s = ByteBuffer.allocate(head + 4 + 8 + 14).order(ByteOrder.LITTLE_ENDIAN);
        s.put("SS+m".getBytes()).putShort((short) 2).putInt(0).put(new byte[20]).putInt(900).putInt(2).putInt(2).put((byte) 3).putShort((short) 0).put((byte) 1).put((byte) 0).put((byte) 0);
        s.putLong(0).putLong(0).putLong(head).putLong(4).putLong(0).putLong(0).putLong(0).putLong(0).putLong(head + 4).putLong(22);
        s.putShort((short) 2).put(id).putShort((short) 8).put(name).putShort((short) 2).put(id).putShort((short) 0);
        s.put("OggS".getBytes()).putInt(500).put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 1).putInt(900).put((byte) 0).put((byte) 1).putFloat(2f).putFloat(0f);
        d = one(of("r", "a.sspm", s.array()));
        if (d != null) { List<Note> n = notes(d, "hard", "main"); ok(d.song.title.equals("Map") && d.song.artist.equals("Me") && n.size() == 2 && n.get(0).lane() == 0 && n.get(1).lane() == 3 && d.song.stems.size() == 1, "rhythia " + n); same(n.get(1).time(), 900, "rhythia time"); }
        d = one(of("de", "Song/song.hard.json", "{\"speed\":9,\"notes\":[{\"$id\":\"1\",\"pos\":-2,\"size\":1,\"_time\":1.5},{\"$id\":\"2\",\"pos\":1.5,\"size\":1,\"_time\":2},{\"$id\":\"3\",\"pos\":4,\"_time\":2.2}],\"links\":[]}", "Song/a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "hard", "main"); ok(n.size() == 2 && n.get(1).lane() == 3, "deemo " + n); same(n.get(0).time(), 1500, "deemo time"); }
        d = one(of("dy", "map_H.xml", "<?xml version=\"1.0\"?><CMap><m_path>Dyna</m_path><m_barPerMin>30</m_barPerMin><m_timeOffset>0</m_timeOffset><m_notes><m_notes><CMapNoteAsset><m_id>0</m_id><m_type>NORMAL</m_type><m_time>1</m_time><m_position>0</m_position><m_width>1</m_width><m_subId>-1</m_subId></CMapNoteAsset><CMapNoteAsset><m_id>1</m_id><m_type>HOLD</m_type><m_time>2</m_time><m_position>4</m_position><m_width>1</m_width><m_subId>2</m_subId></CMapNoteAsset><CMapNoteAsset><m_id>2</m_id><m_type>SUB</m_type><m_time>2.5</m_time><m_position>4</m_position><m_width>1</m_width><m_subId>-1</m_subId></CMapNoteAsset></m_notes></m_notes></CMap>", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "h", "main"); same(n.get(0).time(), 2000, "dynamix"); same(n.get(1).length(), 1000, "dynamix hold"); }
        d = one(of("ba", "band.json", "[{\"type\":\"BPM\",\"beat\":0,\"bpm\":120},{\"type\":\"Single\",\"lane\":6,\"beat\":2},{\"type\":\"Slide\",\"connections\":[{\"lane\":1,\"beat\":4},{\"lane\":3,\"beat\":6}]}]", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "normal", "main"); same(n.get(0).time(), 1000, "bestdori"); same(n.get(1).length(), 1000, "bestdori slide"); ok(n.get(0).lane() == 6 && d.song.charts.get("normal").parts.get("main").lanes == 7, "bestdori lanes"); }
        d = one(of("us", "s.usc", "{\"version\":2,\"usc\":{\"offset\":-0.5,\"objects\":[{\"type\":\"bpm\",\"beat\":0,\"bpm\":120},{\"type\":\"single\",\"beat\":1,\"lane\":-5,\"size\":1},{\"type\":\"slide\",\"connections\":[{\"type\":\"start\",\"beat\":2,\"lane\":4},{\"type\":\"end\",\"beat\":3,\"lane\":0}]}]}}", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "normal", "main"); same(n.get(0).time(), 1000, "usc"); ok(n.get(0).lane() == 0 && n.get(1).lane() == 5, "usc lanes " + n); }
        d = one(of("ro", "lead.xml", "<?xml version='1.0'?><song version=\"7\"><title>Rock</title><arrangement>Lead</arrangement><artistName>B</artistName><averageTempo>140</averageTempo><levels count=\"2\"><level difficulty=\"0\"><notes count=\"1\"><note time=\"1\" string=\"0\" sustain=\"0\"/></notes></level><level difficulty=\"1\"><notes><note time=\"1.0\" string=\"0\" fret=\"3\" sustain=\"0.5\"/><note time=\"2.0\" string=\"5\" fret=\"3\" sustain=\"0\"/></notes><chords><chord time=\"3\"/></chords></level></levels></song>", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "lead", "main"); ok(d.song.title.equals("Rock") && n.size() == 4 && n.get(1).lane() == 5, "rocksmith " + n); same(n.get(0).length(), 500, "rocksmith sustain"); }
        o2jam();
        d = packed("w.mdm", "info.json", "{\"name\":\"Dash\"}", "map2.bms", "#TITLE Dash\n#BPM 120\n#WAV01 a.wav\n#00113:01000100\n", "music.ogg", "x");
        ok(d != null && !d.song.stems.isEmpty(), "muse dash has its music");
    }

    private static void o2jam() {
        ByteBuffer b = ByteBuffer.allocate(1000).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(4, 0x006E6A6F).putFloat(16, 120f).putInt(72, 4);
        b.put(108, "Jam".getBytes()).put(236, "o.ojm".getBytes());
        b.putInt(284, 300).putInt(288, 300).putInt(292, 300).position(300);
        b.putInt(0).putShort((short) 9).putShort((short) 1).putShort((short) 1).put((byte) 0).put((byte) 4);
        b.putInt(1).putShort((short) 2).putShort((short) 2).putShort((short) 1).put((byte) 0).put((byte) 0).putInt(0);
        b.putInt(1).putShort((short) 1).putShort((short) 1).putFloat(240);
        b.putInt(2).putShort((short) 8).putShort((short) 2).putShort((short) 1).put((byte) 0).put((byte) 2).putShort((short) 1).put((byte) 0).put((byte) 3);
        b.putInt(296, b.position());
        ByteBuffer m = ByteBuffer.allocate(28 + 2 * 60).order(ByteOrder.LITTLE_ENDIAN);
        m.put("M30\0".getBytes()).putInt(196608).putInt(16).putInt(2).putInt(28).putInt(120).putInt(0);
        for (int i = 0; i < 2; i++) { byte[] s = "OggSabcd".getBytes(); for (int k = 0; k < 8; k++) s[k] ^= "nami".charAt(k % 4); int at = m.position(); m.put(at, "s".getBytes()).putInt(at + 32, 8).putShort(at + 36, (short) (i == 0 ? 0 : 5)).putShort(at + 44, (short) 0).position(at + 52); m.put(s); }
        Bundle x = of("o", "o2ma1.ojn", java.util.Arrays.copyOf(b.array(), b.position()), "o.ojm", m.array());
        Draft d = one(x);
        if (d == null) return;
        List<Note> n = notes(d, "hard", "main");
        ok(d.song.title.equals("Jam") && n.size() == 2 && n.get(1).lane() == 6, "o2jam " + n);
        same(n.get(0).time(), 2000, "o2jam time"); same(n.get(1).time(), 3000, "o2jam tempo"); same(n.get(1).length(), 500, "o2jam hold");
        try { ok(d.clips.size() == 3 && new String(x.bytes(d.clips.get(0).file())).equals("OggSabcd"), "o2jam sounds " + d.clips); } catch (java.io.IOException e) { ok(false, "o2jam sounds " + e); }
    }

    static void sheets() throws Exception {
        Draft d = one(of("u", "a.ust", "[#SETTING]\nTempo=120\nProjectName=Sing\n" + many(20, i -> "[#%04d]\nLength=480\nLyric=%s\nNoteNum=%d\n".formatted(i, i == 5 ? "R" : "la" + i, 60 + i % 5)) + "[#TRACKEND]\n"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Sing") && s.size() == 19 && d.song.lyricAt(100).startsWith("la0 la1"), "utau " + s.size() + d.song.lyricAt(100)); same(s.get(1)[0], 500, "utau time"); }
        d = one(of("x", "a.ustx", "name: Open\nbpm: 100\nresolution: 480\ntempos:\n- position: 0\n  bpm: 150\ntracks:\n- singer: x\nvoice_parts:\n- duration: 9600\n  name: P\n  track_no: 0\n  position: 1920\n  notes:\n" + many(18, i -> "  - position: " + i * 240 + "\n    duration: 240\n    tone: 62\n    lyric: do\n    pitch:\n      data:\n      - {x: -40, y: 0}\n    vibrato: {length: 0, period: 175}\n") + "  curves: []\nwave_parts: []\n"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Open") && s.size() == 18 && s.get(0)[2] == 62, "ustx " + s.size()); same(s.get(1)[0], 1800, "ustx time"); }
        d = one(of("sv", "a.svp", "{\"version\":113,\"time\":{\"tempo\":[{\"position\":0,\"bpm\":120}]},\"library\":[],\"tracks\":[{\"name\":\"Mai\",\"mainRef\":{\"blickOffset\":0},\"mainGroup\":{\"notes\":[" + many(18, i -> (i > 0 ? "," : "") + "{\"onset\":" + 705600000L * i + ",\"duration\":705600000,\"pitch\":64,\"lyrics\":\"hey\"}") + "]},\"groups\":[]}]}"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; same(s.get(3)[0], 1500, "svp time"); ok(d.song.charts.get("expert").parts.get("mai").instrument.equals("microphone"), "svp part"); }
        d = one(of("vs", "a.vsqx", "<?xml version=\"1.0\"?><vsq4 xmlns=\"http://www.yamaha.co.jp/vocaloid/schema/vsq4/\"><masterTrack><seqName><![CDATA[Miku]]></seqName><resolution>480</resolution><preMeasure>1</preMeasure><tempo><t>0</t><v>12000</v></tempo></masterTrack><vsTrack><name>V</name><vsPart><t>1920</t>" + many(18, i -> "<note><t>" + i * 480 + "</t><dur>400</dur><n>67</n><y>a</y></note>") + "</vsPart></vsTrack></vsq4>"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Miku"), "vsqx title"); same(s.get(2)[0], 1000, "vsqx time"); }
        d = packed("song.vpr", "Project/sequence.json", "{\"version\":{},\"vender\":\"Yamaha Corporation\",\"title\":\"Vp\",\"masterTrack\":{\"tempo\":{\"global\":{\"isEnabled\":false},\"events\":[{\"pos\":0,\"value\":15000}]}},\"tracks\":[{\"name\":\"A\",\"parts\":[{\"pos\":480,\"notes\":[" + many(18, i -> (i > 0 ? "," : "") + "{\"lyric\":\"o\",\"pos\":" + i * 480 + ",\"duration\":480,\"number\":60}") + "]}]}]}");
        if (d != null) same(d.song.synth.get(0).notes.get(1)[0], 800, "vpr time");
        d = one(of("rt", "a.rtttl", "Tune:d=4,o=5,b=120:" + many(9, i -> "8c6,p,d#.,")));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(s.size() == 18 && s.get(0)[2] == 84 && s.get(1)[2] == 75, "rtttl " + s.size() + " " + s.get(0)[2]); same(s.get(1)[0], 750, "rtttl time"); same(s.get(2)[0], 1500, "rtttl dot"); }

        StringBuilder ns = new StringBuilder(), bs = new StringBuilder(), ids = new StringBuilder();
        for (int i = 0; i < 8; i++) { ids.append(i).append(' '); bs.append("<Beat id=\"" + i + "\"><Rhythm ref=\"0\"/><Notes>" + i + "</Notes></Beat>"); ns.append("<Note id=\"" + i + "\">" + (i == 7 ? "<Tie origin=\"false\" destination=\"true\"/>" : "") + "<Properties><Property name=\"Fret\"><Fret>" + (i == 7 ? 6 : i) + "</Fret></Property><Property name=\"String\"><String>1</String></Property></Properties></Note>"); }
        d = packed("riff.gp", "Content/score.gpif", "<?xml version=\"1.0\"?><GPIF><Score><Title><![CDATA[Riff]]></Title><Artist>G</Artist></Score><MasterTrack><Automations><Automation><Type>Tempo</Type><Bar>0</Bar><Position>0</Position><Value>120 2</Value></Automation></Automations></MasterTrack><Tracks><Track id=\"0\"><Name>Gtr</Name><InstrumentSet><Type>steelGuitar</Type></InstrumentSet><Sounds><Sound><MIDI><Program>29</Program></MIDI></Sound></Sounds><Staves><Staff><Properties><Property name=\"Tuning\"><Pitches>38 45 50 55 59 64</Pitches></Property></Properties></Staff></Staves></Track></Tracks><MasterBars><MasterBar><Time>4/4</Time><Repeat start=\"true\" end=\"false\" count=\"0\"/><Bars>0</Bars></MasterBar><MasterBar><Time>4/4</Time><Repeat start=\"false\" end=\"true\" count=\"2\"/><Bars>0</Bars></MasterBar></MasterBars><Bars><Bar id=\"0\"><Voices>0 -1 -1 -1</Voices></Bar></Bars><Voices><Voice id=\"0\"><Beats>" + ids + "</Beats></Voice></Voices><Beats>" + bs + "</Beats><Notes>" + ns + "</Notes><Rhythms><Rhythm id=\"0\"><NoteValue>Eighth</NoteValue></Rhythm></Rhythms></GPIF>");
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Riff") && s.size() == 28 && s.get(0)[2] == 45, "guitar pro " + s.size() + " " + s.get(0)[2]); same(s.get(1)[0], 250, "guitar pro time"); same(s.get(6)[1], 500, "guitar pro tie"); same(s.get(7)[0], 2000, "guitar pro bar"); }
        String chord = "<Chord><durationType>eighth</durationType><Note><pitch>%d</pitch></Note></Chord>";
        d = packed("s.mscz", "META-INF/container.xml", "<container/>", "s.mscx", "<?xml version=\"1.0\"?><museScore version=\"3.02\"><Score><metaTag name=\"composer\">C</metaTag><metaTag name=\"workTitle\">Muse</metaTag><Part><Staff id=\"1\"/><trackName>Flute</trackName><Instrument><Channel><program value=\"73\"/></Channel></Instrument></Part><Staff id=\"1\"><VBox/><Measure><startRepeat/><voice><TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig><Tempo><tempo>2</tempo></Tempo>" + many(8, i -> chord.formatted(60 + i)) + "</voice></Measure><Measure><voice><Tuplet><normalNotes>2</normalNotes><actualNotes>3</actualNotes></Tuplet>" + many(3, i -> chord.formatted(72)) + "<endTuplet/><Rest><durationType>half</durationType><dots>1</dots></Rest></voice><endRepeat>2</endRepeat></Measure></Staff></Score></museScore>");
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Muse") && d.song.artist.equals("C") && s.size() == 22, "musescore " + s.size()); same(s.get(9)[0], 2166.7, "musescore triplet"); same(s.get(11)[0], 4000, "musescore repeat"); }
    }

    static void tracker() {
        // four channels, one looped sample; a tune at 125 (6 ticks a row = 120 ms)
        ByteBuffer m = ByteBuffer.allocate(1084 + 1024 + 64);
        m.put("chip tune".getBytes());
        m.position(20); m.put("lead".getBytes()); m.putShort(42, (short) 32).put(45, (byte) 64).putShort(46, (short) 0).putShort(48, (short) 32);
        m.put(950, (byte) 1).put(951, (byte) 127);
        m.put(1080, "M.K.".getBytes());
        int[] per = {428, 381, 339, 320, 285, 254, 226, 214};
        for (int r = 0; r < 32; r++) { int at = 1084 + r * 2 * 16, p = per[r % 8]; m.put(at, (byte) (p >> 8)).put(at + 1, (byte) p).put(at + 2, (byte) (0x10 | (r == 31 ? 0xC : 0))).put(at + 3, (byte) (r == 31 ? 0x20 : 0)); }
        for (int i = 0; i < 64; i++) m.put(1084 + 1024 + i, (byte) (i % 32 < 16 ? 90 : -90));
        Bundle b = of("t", "tune.mod", m.array());
        Draft d = one(b);
        if (d == null) return;
        List<Note> n = d.song.charts.get("expert").parts.values().iterator().next().notes;
        ok(d.song.title.equals("chip tune") && n.size() >= 30, "mod notes " + n.size());
        same(n.get(1).time(), 240, "mod time");
        same(d.song.timing.get(0)[1], 125, "mod tempo");
        try { byte[] w = b.bytes(d.song.stems.get(0).file); ok(Math.abs(w.length - 44 - 7680 * 88.2) < 400, "mod length " + w.length); } catch (java.io.IOException e) { ok(false, "mod music " + e); }
    }
    private MoreTests() {}
}
