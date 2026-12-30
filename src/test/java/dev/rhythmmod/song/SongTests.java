package dev.rhythmmod.song;

import dev.rhythmmod.song.imports.Bundle;
import dev.rhythmmod.song.imports.Draft;
import dev.rhythmmod.song.imports.Importer;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Checks for everything that doesn't need Minecraft: gradle songTests, or run it with plain java. */
public final class SongTests {
    static int checks, bad;
    static void ok(boolean b, String what) { checks++; if (!b) { bad++; System.out.println("FAILED: " + what); } }
    static void same(double a, double b, String what) { ok(Math.abs(a - b) < .6, what + ": " + a + " instead of " + b); }

    static Draft one(Bundle b) {
        Importer.Result r = Importer.read(b);
        if (r.songs.size() != 1) { ok(false, b.name + ": " + r.songs.size() + " songs, " + r.problems); return null; }
        ok(r.problems.isEmpty(), b.name + " problems: " + r.problems);
        return r.songs.get(0);
    }
    static List<Note> notes(Draft d, String diff, String part) { return d.song.charts.get(diff).parts.get(part).notes; }

    public static void main(String[] a) throws Exception {
        fnf(); deltarune(); others(); hero(); midi(); nbs(); audio(); run(); store(); FormatTests.all(); DeviceTests.wii(); DeviceTests.lights();
        if (a.length > 0) for (String p : a) { Importer.Result r = Importer.read(Bundle.open(Path.of(p))); System.out.println(p + ": " + r.problems); for (Draft d : r.songs) { System.out.println("  " + d.song.title + " / " + d.song.artist + " " + d.song.timing.get(0)[1] + " bpm, " + d.song.stems.size() + " stems, " + d.song.lyrics.size() + " lyrics, " + d.notes); d.song.charts.forEach((k, c) -> c.parts.forEach((i, x) -> System.out.println("    " + k + " " + i + " " + x.lanes + "K " + x.notes.size()))); } }
        System.out.println(checks - bad + " of " + checks + " checks passed");
        if (bad > 0) System.exit(1);
    }

    static void fnf() {
        Bundle b = new Bundle("legacy");
        String song = "{\"song\":{\"song\":\"Test-Song\",\"bpm\":150,\"speed\":2.4,\"notes\":[{\"mustHitSection\":false,\"lengthInSteps\":16,\"sectionNotes\":[[0,0,0],[400,5,300],[800,-1,\"x\"]]},{\"mustHitSection\":true,\"changeBPM\":true,\"bpm\":100,\"lengthInSteps\":16,\"sectionNotes\":[[1600,3,0],[2000,6,0],[2100,1,0,\"Hurt Note\"]]}]}}\u0000\u0000";
        b.add("mods/data/test-song/test-song-hard.json", song);
        b.add("mods/data/test-song/test-song.json", song);
        b.add("mods/data/test-song/events.json", "{\"song\":{\"notes\":[]}}");
        b.add("mods/songs/test-song/Inst.ogg", "x"); b.add("mods/songs/test-song/Voices-Player.ogg", "x"); b.add("mods/songs/test-song/Voices-Opponent.ogg", "x"); b.add("mods/songs/other/Inst.ogg", "x");
        Draft d = one(b);
        if (d != null) {
            ok(d.song.title.equals("Test Song"), "title " + d.song.title);
            ok(d.song.charts.keySet().toString().equals("[normal, hard]"), "difficulties " + d.song.charts.keySet());
            ok(notes(d, "hard", "opponent").size() == 2 && notes(d, "hard", "player").size() == 3 && notes(d, "hard", "player").get(2).kind() == Kind.MINE, "sides " + d.song.toJson());
            same(notes(d, "hard", "player").get(0).time(), 400, "their section, my note");
            ok(notes(d, "hard", "opponent").get(1).lane() == 2, "my section, their note");
            same(d.song.timing.get(1)[0], 1600, "tempo change"); ok(d.song.timing.get(1)[1] == 100, "new tempo");
            ok(d.song.stems.size() == 3 && d.song.stems.get(0).file.contains("test-song/Inst"), "stems");
            ok(d.song.stems.stream().anyMatch(s -> "player".equals(s.part)) && d.song.stems.stream().anyMatch(s -> "opponent".equals(s.part)), "whose voice is whose");
            ok(d.song.focusAt(100) == 1 && d.song.focusAt(1700) == 0, "camera");
        }
        b = new Bundle("psych1");
        b.add("x.json", "{\"song\":\"New\",\"format\":\"psych_v1\",\"bpm\":100,\"speed\":1,\"notes\":[{\"sectionBeats\":4,\"mustHitSection\":false,\"sectionNotes\":[[0,1,0],[500,4,0]]}]}");
        d = one(b);
        if (d != null) ok(notes(d, "normal", "player").get(0).lane() == 1 && notes(d, "normal", "opponent").get(0).lane() == 0, "psych 1.0 lanes");
        b = new Bundle("vslice");
        b.add("bopeebo-chart.json", "{\"version\":\"2.0.0\",\"scrollSpeed\":{\"default\":1.5,\"hard\":3},\"events\":[{\"t\":0,\"e\":\"FocusCamera\",\"v\":{\"char\":1}},{\"t\":900,\"e\":\"FocusCamera\",\"v\":0}],\"notes\":{\"easy\":[{\"t\":0,\"d\":4}],\"hard\":[{\"t\":100,\"d\":2,\"l\":250},{\"t\":600,\"d\":7}]}}");
        b.add("bopeebo-metadata.json", "{\"songName\":\"Bopeebo\",\"artist\":\"Someone\",\"timeChanges\":[{\"t\":0,\"bpm\":100}],\"playData\":{}}");
        b.add("Inst.ogg", "x"); b.add("Voices-bf.ogg", "x"); b.add("Voices-dad.ogg", "x");
        d = one(b);
        if (d != null) {
            ok(d.song.title.equals("Bopeebo") && d.song.artist.equals("Someone"), "v-slice details");
            ok(d.song.charts.get("hard").speed == 3 && notes(d, "hard", "opponent").get(0).lane() == 3, "v-slice notes");
            ok(d.song.stems.size() == 3 && "player".equals(d.song.stems.get(1).part) && "opponent".equals(d.song.stems.get(2).part), "v-slice voices");
            ok(d.song.focusAt(10) == 1 && d.song.focusAt(950) == 0, "v-slice camera");
        }
        b = new Bundle("codename");
        b.add("songs/ugh/charts/hard.json", "{\"codenameChart\":true,\"scrollSpeed\":2,\"strumLines\":[{\"type\":0,\"notes\":[{\"time\":0,\"id\":0,\"sLen\":0,\"type\":0}]},{\"type\":1,\"notes\":[{\"time\":500,\"id\":3,\"sLen\":200,\"type\":0}]}],\"events\":[]}");
        b.add("songs/ugh/meta.json", "{\"displayName\":\"Ugh\",\"bpm\":160}"); b.add("songs/ugh/song/Inst.ogg", "x"); b.add("songs/ugh/song/Voices.ogg", "x");
        d = one(b);
        if (d != null) ok(d.song.title.equals("Ugh") && d.song.timing.get(0)[1] == 160 && notes(d, "hard", "player").get(0).lane() == 3 && d.song.stems.size() == 2, "codename");
    }

    static void deltarune() {
        Bundle b = new Bundle("ers");
        b.add("SongCharts/music_timing_customsong2.txt", "1,0,0\r\n1.5,1,2.5\r\n"); b.add("SongCharts/music_timing_customsong2_drums.txt", "1,0,0\n"); b.add("SongCharts/music_timing_customsong2_vocals.txt", "4,2,5\n");
        b.add("SongCharts/music_timing_customsong2_hard.txt", "1,0,0\n1.2,0,0\n1.4,0,0\n");
        b.add("SongCharts/music_timing_customsong_info2.txt", "CUSTOM_SONGS\\a_no.ogg\nCUSTOM_SONGS\\a.ogg\n60\n140\n150\n1,2,3,4,5\n\n\n0\nMy Tune\ntrue\n");
        b.add("SongCharts/music_timing_customsong_lyrics2.txt", "4,Hello there,\n5,\n"); b.add("mus/CUSTOM_SONGS/a.ogg", "x"); b.add("mus/CUSTOM_SONGS/a_no.ogg", "x");
        Draft d = one(b);
        if (d != null) {
            ok(d.song.title.equals("My Tune") && d.song.timing.get(0)[1] == 140, "ERS details");
            ok(d.song.charts.get("normal").parts.size() == 3 && d.song.charts.containsKey("hard"), "ERS parts " + d.song.charts);
            same(notes(d, "normal", "kris").get(1).length(), 1000, "ERS hold");
            ok(d.song.stems.size() == 2 && d.song.stems.get(0).file.endsWith("a_no.ogg") && "kris".equals(d.song.stems.get(1).part), "ERS both files");
            ok(d.song.lyricAt(4100).equals("Hello there") && d.song.lyricAt(5100).isEmpty(), "ERS lyrics");
        }
        b = new Bundle("neo");
        b.add("Song.neo", "Version:4\nAuthor: \"me\"\nBPM: \"132\"\nMusic file: \"tune.ogg\"\n\n0|0|0\n0.8|1|1.5\n\n1|0|0\n\n2|2|3\n\n1.5|Hel-lo\n2.5|\n");
        b.add("tune.ogg", "x"); b.add("Song_hard.neo", "Version:3\nBPM: \"132\"\n\n(/!\\ Chart saved below /!\\)\n0,0,0\n0.2,1,0\n");
        d = one(b);
        if (d != null) ok(d.song.timing.get(0)[1] == 132 && notes(d, "normal", "kris").size() == 2 && notes(d, "normal", "ralsei").size() == 1 && notes(d, "hard", "kris").size() == 2 && d.song.lyricAt(1600).equals("Hel-lo") && d.song.stems.size() == 1, "NEO " + d.song.toJson());
    }

    static void others() {
        Bundle b = new Bundle("osu");
        b.add("m.osu", "osu file format v14\n\n[General]\nAudioFilename: audio.mp3\nMode: 3\n\n[Metadata]\nTitle:Tune\nArtist:A\nVersion:4K Hard\n\n[Difficulty]\nCircleSize:4\n\n[TimingPoints]\n100,500,4,1,0,50,1,0\n\n[HitObjects]\n64,192,100,1,0,0:0:0:0:\n448,192,600,128,0,1100:0:0:0:0:\n");
        b.add("s.osu", "[General]\nAudioFilename: audio.mp3\nMode: 0\n[Metadata]\nTitle:Tune\nVersion:Normal\n[Difficulty]\nSliderMultiplier:1.4\n[TimingPoints]\n100,500,4,1,0,50,1,0\n[HitObjects]\n10,10,100,1,0\n500,10,600,2,0,L|200:10,1,280\n256,192,2000,12,0,3000\n");
        b.add("audio.mp3", "x");
        Draft d = one(b);
        if (d != null) {
            List<Note> n = notes(d, "4K Hard", "main");
            ok(n.get(0).lane() == 0 && n.get(1).lane() == 3, "mania lanes"); same(n.get(1).length(), 500, "mania hold");
            same(notes(d, "Normal", "main").get(1).length(), 1000, "slider"); same(d.song.timing.get(0)[1], 120, "osu bpm");
        }
        b = new Bundle("sm");
        b.add("a.sm", "#TITLE:Step;\n#ARTIST:B;\n#MUSIC:a.ogg;\n#OFFSET:-0.5;\n#BPMS:0.000=120.000,4.000=240.000;\n#STOPS:6.000=1.000;\n#NOTES:\n     dance-single:\n     :\n     Hard:\n     9:\n     0,0,0,0,0:\n1000\n0100\n0020\n0000\n,\n0030\n0000\n000M\n0001\n;\n");
        b.add("a.ogg", "x");
        d = one(b);
        if (d != null) {
            List<Note> n = notes(d, "hard", "main");
            same(n.get(0).time(), 500, "sm offset"); same(n.get(2).time(), 1500, "sm row"); same(n.get(2).length(), 1000, "sm hold");
            ok(n.get(3).kind() == Kind.MINE, "sm mines"); same(n.get(4).time(), 500 + 2000 + 750 + 1000, "sm tempo change and stop"); ok(n.size() == 5, "sm count");
        }
        b = new Bundle("qua");
        b.add("q.qua", "AudioFile: a.mp3\nMode: Keys7\nTitle: 'Q: one'\nArtist: C\nDifficultyName: Hard\nTimingPoints:\n- StartTime: 0\n  Bpm: 170\nHitObjects:\n- StartTime: 100\n  Lane: 7\n  KeySounds: []\n- StartTime: 500\n  Lane: 1\n  EndTime: 900\n"); b.add("a.mp3", "x");
        d = one(b);
        if (d != null) { Part p = d.song.charts.get("Hard").parts.get("main"); ok(p.lanes == 7 && p.notes.get(0).lane() == 6 && p.notes.get(1).length() == 400 && d.song.title.equals("Q: one"), "quaver"); }
        b = new Bundle("mc");
        b.add("m.mc", "{\"meta\":{\"mode\":0,\"version\":\"4K\",\"mode_ext\":{\"column\":4},\"song\":{\"title\":\"M\",\"artist\":\"N\"}},\"time\":[{\"beat\":[0,0,1],\"bpm\":120}],\"note\":[{\"beat\":[1,1,2],\"column\":2},{\"beat\":[4,0,1],\"endbeat\":[6,0,1],\"column\":0},{\"beat\":[0,0,1],\"sound\":\"a.ogg\",\"offset\":100,\"vol\":100,\"type\":1}]}"); b.add("a.ogg", "x");
        d = one(b);
        if (d != null) { same(notes(d, "4K", "main").get(0).time(), 650, "malody"); same(notes(d, "4K", "main").get(1).length(), 1000, "malody hold"); }
        b = new Bundle("bs");
        b.add("Info.dat", "{\"_songName\":\"Saber\",\"_songAuthorName\":\"D\",\"_beatsPerMinute\":120,\"_songFilename\":\"song.egg\",\"_difficultyBeatmapSets\":[{\"_beatmapCharacteristicName\":\"Standard\",\"_difficultyBeatmaps\":[{\"_difficulty\":\"Easy\",\"_beatmapFilename\":\"E.dat\"},{\"_difficulty\":\"ExpertPlus\",\"_beatmapFilename\":\"X.dat\"}]}]}");
        b.add("E.dat", "{\"_notes\":[{\"_time\":4,\"_lineIndex\":2,\"_type\":1},{\"_time\":5,\"_lineIndex\":2,\"_type\":3}]}"); b.add("X.dat", "{\"version\":\"3.3.0\",\"colorNotes\":[{\"b\":2,\"x\":1},{\"b\":3,\"x\":3}]}"); b.add("song.egg", "x");
        d = one(b);
        if (d != null) { same(notes(d, "easy", "main").get(0).time(), 2000, "beat saber"); ok(notes(d, "easy", "main").size() == 2 && notes(d, "easy", "main").get(1).kind() == Kind.MINE && notes(d, "expert+", "main").size() == 2, "beat saber v3"); }
    }

    static void hero() {
        Bundle b = new Bundle("ch");
        b.add("notes.chart", "[Song]\n{\n  Name = \"Hero\"\n  Resolution = 192\n  Offset = 0\n}\n[SyncTrack]\n{\n  0 = TS 4\n  0 = B 120000\n}\n[Events]\n{\n  192 = E \"lyric Hel-\"\n  200 = E \"lyric lo\"\n  300 = E \"phrase_end\"\n}\n[ExpertSingle]\n{\n  192 = N 0 0\n  384 = N 4 192\n  384 = N 5 0\n  576 = N 7 0\n}\n[ExpertDrums]\n{\n  0 = N 0 0\n  192 = N 1 0\n}\n");
        b.add("song.ini", "[song]\nname = Hero Song\nartist = E\n"); b.add("song.ogg", "x"); b.add("guitar.ogg", "x"); b.add("drums_1.ogg", "x");
        Draft d = one(b);
        if (d == null) return;
        ok(d.song.title.equals("Hero Song") && d.song.stems.size() == 3 && d.song.lyricAt(520).equals("Hello"), "clone hero details " + d.song.lyricAt(520));
        List<Note> n = notes(d, "expert", "guitar");
        ok(n.size() == 3 && n.get(1).lane() == 4 && d.song.charts.get("expert").parts.get("drums").notes.size() == 2, "clone hero notes");
        same(n.get(1).length(), 500, "clone hero hold");
    }

    static byte[] midiFile() {
        ByteArrayOutputStream t = new ByteArrayOutputStream();
        t.writeBytes(new byte[]{0, (byte) 0xFF, 0x51, 3, 0x07, (byte) 0xA1, 0x20, 0, (byte) 0xC0, 33}); // 120 bpm, bass
        for (int i = 0; i < 64; i++) t.writeBytes(new byte[]{0, (byte) 0x90, (byte) (40 + i % 5), 100, 96, (byte) (40 + i % 5), 0}); // running status, half beats and no rests
        for (int i = 0; i < 32; i++) t.writeBytes(new byte[]{0, (byte) 0x99, (byte) (i % 2 == 0 ? 36 : 38), 100, 96, (byte) 0x89, (byte) (i % 2 == 0 ? 36 : 38), 0});
        t.writeBytes(new byte[]{0, (byte) 0xFF, 0x2F, 0});
        ByteBuffer o = ByteBuffer.allocate(22 + t.size());
        o.put("MThd".getBytes()).putInt(6).putShort((short) 0).putShort((short) 1).putShort((short) 192).put("MTrk".getBytes()).putInt(t.size()).put(t.toByteArray());
        return o.array();
    }
    static void midi() {
        Bundle b = new Bundle("mid");
        b.add("my_tune.mid", midiFile());
        Draft d = one(b);
        if (d == null) return;
        ok(d.song.charts.size() == 4 && d.song.synth.size() == 2 && d.song.charts.get("expert").parts.size() == 2, "midi parts " + d.song.charts.get("expert").parts.keySet());
        Part p = d.song.charts.get("expert").parts.values().iterator().next();
        ok(p.instrument.equals("bass_guitar") && p.notes.size() == 64, "midi bass " + p.instrument + " " + p.notes.size());
        same(p.notes.get(1).time(), 250, "midi time");
        ok(notes(d, "easy", p.id).size() < notes(d, "hard", p.id).size() && notes(d, "easy", p.id).size() >= 16, "easier is fewer");
        short[] s = Synth.render(d.song.synth, d.song.length);
        int max = 0; for (short v : s) max = Math.max(max, Math.abs(v));
        ok(max > 3000 && max <= 32767, "synth is heard: " + max);
    }

    static void nbs() {
        ByteBuffer o = ByteBuffer.allocate(4000).order(ByteOrder.LITTLE_ENDIAN);
        o.putShort((short) 0).put((byte) 4).put((byte) 16).putShort((short) 80).putShort((short) 1);
        for (String s : new String[]{"Blocks", "F", "", ""}) o.putInt(s.length()).put(s.getBytes());
        o.putShort((short) 1000).put((byte) 0).put((byte) 0).put((byte) 4);
        for (int i = 0; i < 5; i++) o.putInt(0);
        o.putInt(0).put((byte) 0).put((byte) 0).putShort((short) 0);
        for (int i = 0; i < 40; i++) { o.putShort((short) (i == 0 ? 1 : 2)); o.putShort((short) 1).put((byte) 0).put((byte) (45 + i % 3)).put((byte) 100).put((byte) 100).putShort((short) 0); o.putShort((short) 0); }
        o.putShort((short) 0).putInt(0).put((byte) 0).put((byte) 100).put((byte) 100);
        Bundle b = new Bundle("nbs");
        b.add("a.nbs", java.util.Arrays.copyOf(o.array(), o.position()));
        Draft d = one(b);
        if (d != null) { ok(d.song.title.equals("Blocks") && d.song.synth.get(0).notes.size() == 40 && d.song.synth.get(0).notes.get(0)[2] == 66, "nbs"); same(d.song.synth.get(0).notes.get(1)[0], 200, "nbs time"); }
    }

    /** A made-up song with a known tempo has to come back with that tempo, on the beat. */
    static void audio() {
        for (double bpm : new double[]{92, 128, 150, 174}) {
            Song src = new Song();
            SynthTrack dr = new SynthTrack(), l = new SynthTrack(), ba = new SynthTrack();
            dr.drums = true; l.program = 0; ba.program = 33;
            double beat = 60000 / bpm, off = 137;
            int[] tune = {72, 74, 76, 79, 76, 74, 72, 67};
            for (int i = 0; i < 160; i++) {
                double t = off + i * beat;
                dr.notes.add(new double[]{t, 100, i % 2 == 0 ? 36 : 38, 1});
                dr.notes.add(new double[]{t + beat / 2, 100, 42, .7});
                l.notes.add(new double[]{t, beat * .4, tune[i % 8], .8});
                if (i % 4 == 3) l.notes.add(new double[]{t + beat / 2, beat * .4, tune[(i + 3) % 8], .8});
                if (i % 2 == 0) ba.notes.add(new double[]{t, beat, 36 + i / 8 % 4, .9});
            }
            short[] pcm = Synth.render(List.of(dr, l, ba), off + 161 * beat);
            float[] x = new float[pcm.length];
            for (int i = 0; i < x.length; i++) x[i] = pcm[i] / 32768f;
            Song s = new Song();
            long start = System.nanoTime();
            Charter.fromAudio(s, x, Synth.RATE);
            double took = (System.nanoTime() - start) / 1e9;
            ok(s.tidy(), "audio chart");
            double got = s.timing.get(0)[1], phase = ((s.timing.get(0)[0] - off) / beat % 1 + 1) % 1;
            ok(Math.abs(got - bpm) < .1, "tempo of " + bpm + " heard as " + got);
            ok(Math.min(phase, 1 - phase) * beat < 28 || Math.abs(phase - .5) * beat < 28, "beat off by " + Math.min(phase, 1 - phase) * beat + " ms at " + bpm);
            int on = 0, all = 0;
            for (Note n : s.charts.get("hard").parts.get("lead").notes) { all++; double q = (n.time() - off) / (beat / 2); if (Math.abs(q - Math.rint(q)) * beat / 2 < 35) on++; }
            ok(all > 100 && on > all * .9, "lead notes on the beat at " + bpm + ": " + on + " of " + all);
            int[] c = new int[4];
            for (int i = 0; i < 4; i++) c[i] = s.charts.get(Charter.DIFFS[i]).parts.get("lead").notes.size();
            ok(c[0] < c[2] && c[0] > 20, "sizes " + java.util.Arrays.toString(c));
            System.out.printf("  %.0f bpm: heard %.2f, first beat %.0f ms off, lead %s, drums %d, %.1f s%n", bpm, got, Math.min(phase, 1 - phase) * beat, java.util.Arrays.toString(c), s.charts.get("hard").parts.get("drums").notes.size(), took);
        }
    }

    static void run() {
        Part p = new Part("a", "A", "piano");
        for (int i = 0; i < 4; i++) p.notes.add(new Note(1000 + i * 500, i, i == 3 ? 1000 : 0, -1));
        Run r = new Run(p);
        ok(r.press(0, 500) == -1 && r.combo == 0, "pressing early does nothing");
        ok(r.press(0, 1020) == 0 && r.last == Run.Judge.SICK, "sick");
        ok(r.press(1, 1580) == 1 && r.last == Run.Judge.GOOD, "good");
        ok(r.update(2200).equals(List.of(2)) && r.combo == 0 && r.counts[4] == 1, "missed");
        ok(r.press(3, 2500) == 3 && r.held(3), "holding");
        r.update(3000); r.release(3, 3000); r.update(3100); ok(r.held(3), "a moment's grace"); r.press(3, 3120); r.update(3600);
        ok(!r.held(3) && r.done(3600) && r.combo == 1, "hold finished " + r.combo);
        same(r.score, 350 + 200 + 1 + 350 + 200, "score");
    }

    static void store() throws Exception {
        Path dir = Files.createTempDirectory("songs");
        Bundle b = new Bundle("x");
        b.add("a.osu", "[General]\nAudioFilename: au.weird.mp3\nMode: 3\n[Metadata]\nTitle:../../Bad: name?\n[Difficulty]\nCircleSize:4\n[TimingPoints]\n0,500\n[HitObjects]\n64,192,100,1,0\n"); b.add("au.weird.mp3", "sound");
        Draft d = one(b);
        Path p = Store.save(d, b, dir, (n, x) -> x);
        ok(p.getParent().equals(dir) && Files.exists(p.resolve("music.mp3")), "saved in the right place: " + p);
        Song s = Store.load(p);
        Path q = Store.unpack(Store.pack(p), dir.resolve("other"), s.id);
        ok(Store.load(q).id.equals(s.id), "arrives the same");
        ok(Store.save(one(b), b, dir, (n, x) -> x).equals(p), "not saved twice");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (var z = new java.util.zip.ZipOutputStream(o)) { z.putNextEntry(new java.util.zip.ZipEntry("../evil.ogg")); z.write(1); }
        boolean threw = false;
        try { Store.unpack(o.toByteArray(), dir.resolve("other"), "0".repeat(40)); } catch (java.io.IOException e) { threw = true; }
        ok(threw && !Files.exists(dir.resolve("evil.ogg")), "names can't climb out");
        Store.delete(dir);
    }
}
