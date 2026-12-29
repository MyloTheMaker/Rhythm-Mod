package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Tempo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Clone Hero, YARG and Guitar Hero style songs: notes.chart or notes.mid, song.ini and an audio file per instrument. */
final class CloneHero {
    private static final String[] DIFFS = {"easy", "medium", "hard", "expert"};
    private record Line(String id, String name, String instrument) {}
    private static final Line LEAD = new Line("guitar", "Lead guitar", "electric_guitar"), RHYTHM = new Line("rhythm", "Rhythm guitar", "acoustic_guitar"),
        BASS = new Line("bass", "Bass", "bass_guitar"), DRUMS = new Line("drums", "Drums", "drum_kit"), KEYS = new Line("keys", "Keys", "keytar");

    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        for (String n : b.charts()) {
            boolean chart = Bundle.ext(n).equals("chart"), mid = Bundle.base(n).equalsIgnoreCase("notes.mid");
            if (!chart && !mid || taken.contains(n) || mid && b.only == null && b.has(Bundle.dir(n) + "notes.chart")) continue;
            Importer.attempt(n, problems, () -> {
                Draft d = new Draft("Clone Hero");
                d.song.title = b.name;
                if (chart) chart(b, n, d); else if (!midi(b, n, d)) return;
                taken.add(n);
                String ini = Bundle.dir(n) + "song.ini";
                if (b.has(ini)) for (String l : b.text(ini).lines().toList()) {
                    String[] a = l.split("=", 2);
                    if (a.length < 2 || a[1].isBlank()) continue;
                    String v = a[1].trim().replaceAll("<[^>]*>", "");
                    switch (a[0].trim().toLowerCase(Locale.ROOT)) { case "name" -> d.song.title = v; case "artist" -> d.song.artist = v; case "preview_start_time" -> { if (Deltarune.num(v, 0) > 0) d.song.preview = Deltarune.num(v, 0); } default -> { } }
                }
                for (String a : b.audioIn(Bundle.dir(n))) {
                    String s = Bundle.stem(Bundle.base(a)).toLowerCase(Locale.ROOT).replaceAll("_\\d$", "");
                    if (s.equals("preview") || s.equals("crowd") || s.equals("video")) continue;
                    d.stem(a, switch (s) { case "guitar" -> "guitar"; case "bass" -> "bass"; case "rhythm" -> "rhythm"; case "drums" -> "drums"; case "keys" -> "keys"; default -> null; });
                }
                if (d.song.stems.isEmpty()) d.notes.add(d.song.title + " needs its music (song.ogg) beside the chart");
                out.add(d);
            });
        }
    }

    private static Part part(Song2 s, String diff, Line k) { return s.get(diff).parts.computeIfAbsent(k.id, i -> new Part(k.id, k.name, k.instrument)).lanes(5); }
    /** difficulties, made as they're needed */
    private record Song2(LinkedHashMap<String, Chart> m) { Chart get(String d) { return m.computeIfAbsent(d, k -> { Chart c = new Chart(); c.speed = 1.8; return c; }); } }

    private static void done(Song2 s, Draft d) { for (String k : DIFFS) if (s.m.containsKey(k)) d.song.charts.put(k, s.m.get(k)); }

    private static void chart(Bundle b, String n, Draft d) throws Exception {
        Map<String, List<String[]>> secs = new HashMap<>();
        List<String[]> cur = null;
        for (String l : b.text(n).lines().toList()) {
            l = l.trim();
            if (l.startsWith("[") && l.endsWith("]")) secs.put(l.substring(1, l.length() - 1), cur = new ArrayList<>());
            else if (cur != null && l.contains("=")) cur.add(new String[]{l.substring(0, l.indexOf('=')).trim(), l.substring(l.indexOf('=') + 1).trim()});
        }
        double res = 192, off = 0;
        for (String[] a : secs.getOrDefault("Song", List.of())) {
            String v = a[1].replaceAll("^\"|\"$", "").trim();
            switch (a[0]) { case "Resolution" -> res = Deltarune.num(v, 192); case "Offset" -> off = Deltarune.num(v, 0) * 1000; case "Name" -> d.song.title = v; case "Artist" -> d.song.artist = v; default -> { } }
        }
        Tempo t = new Tempo();
        for (String[] a : secs.getOrDefault("SyncTrack", List.of())) { String[] v = a[1].split("\\s+"); if (v[0].equals("B") && v.length > 1) t.bpm(Deltarune.num(a[0], 0) / res, Deltarune.num(v[1], 120000) / 1000); }
        t.write(d.song, off);
        for (String[] a : secs.getOrDefault("Events", List.of())) {
            String v = a[1].replaceAll("^E\\s+\"?|\"$", "");
            if (v.startsWith("lyric ")) d.song.lyrics.add(new Object[]{t.ms(Deltarune.num(a[0], 0) / res) + off, v.substring(6)});
            else if (v.startsWith("section ")) d.song.cues.add(new Cue(t.ms(Deltarune.num(a[0], 0) / res) + off, "section", "", v.substring(8).replaceFirst("^prc_", "").replace('_', ' ').trim(), 0, 0));
            else if (v.equals("phrase_end")) d.song.lyrics.add(new Object[]{t.ms(Deltarune.num(a[0], 0) / res) + off, "\n"});
        }
        join(d);
        Song2 s = new Song2(new LinkedHashMap<>());
        Map<String, Line> kinds = Map.of("Single", LEAD, "DoubleGuitar", RHYTHM, "DoubleRhythm", RHYTHM, "DoubleBass", BASS, "Drums", DRUMS, "Keyboard", KEYS);
        for (String diff : DIFFS) for (var k : kinds.entrySet()) {
            List<String[]> rows = secs.get(Character.toUpperCase(diff.charAt(0)) + diff.substring(1) + k.getKey());
            if (rows == null) continue;
            boolean drums = k.getValue() == DRUMS;
            // star power phrases: their notes are the golden ones
            List<double[]> stars = new ArrayList<>();
            for (String[] a : rows) { String[] v = a[1].split("\\s+"); if (v[0].equals("S") && v.length > 2 && v[1].equals("2")) stars.add(new double[]{Deltarune.num(a[0], 0), Deltarune.num(a[0], 0) + Deltarune.num(v[2], 0)}); }
            for (String[] a : rows) {
                String[] v = a[1].split("\\s+");
                if (!v[0].equals("N") || v.length < 3) continue;
                int f = (int) Deltarune.num(v[1], 9);
                if (f == 7 && !drums) f = 2; // an open strum
                if (f > 4) { if (drums && f == 5) f = 4; else continue; }
                double at = Deltarune.num(a[0], 0) / res, len = Deltarune.num(v[2], 0) / res, ms = t.ms(at) + off;
                part(s, diff, k.getValue()).notes.add(new Note(ms, f, len > 0 && !drums ? t.ms(at + len) + off - ms : 0, -1, stars.stream().anyMatch(q -> Deltarune.num(a[0], 0) >= q[0] && Deltarune.num(a[0], 0) < q[1]) ? Kind.GOLD : Kind.NORMAL));
            }
        }
        done(s, d);
    }

    /** False = an ordinary MIDI file that happens to be called notes.mid */
    private static boolean midi(Bundle b, String n, Draft d) throws Exception {
        MidiFile f = new MidiFile(b.bytes(n));
        Song2 s = new Song2(new LinkedHashMap<>());
        Map<String, Line> kinds = new HashMap<>(Map.of("PART GUITAR", LEAD, "T1 GEMS", LEAD, "PART RHYTHM", RHYTHM, "PART GUITAR COOP", RHYTHM, "PART BASS", BASS, "PART DRUMS", DRUMS, "PART KEYS", KEYS));
        boolean any = false;
        for (MidiFile.Track tr : f.tracks) {
            Line k = kinds.get(tr.name.toUpperCase(Locale.ROOT));
            if (tr.name.equalsIgnoreCase("PART VOCALS")) {
                for (Object[] x : tr.texts) if (!((String) x[1]).startsWith("[")) d.song.lyrics.add(new Object[]{f.tempo.ms((double) x[0]), x[1]});
                for (MidiFile.Key key : tr.all()) if (key.pitch() == 105) d.song.lyrics.add(new Object[]{f.tempo.ms(key.end()), "\n"});
            }
            if (tr.name.equalsIgnoreCase("EVENTS")) for (Object[] x : tr.texts) { String v = ((String) x[1]).replaceAll("[\\[\\]]", "").trim(); if (v.startsWith("section ") || v.startsWith("prc_")) d.song.cues.add(new Cue(f.tempo.ms((double) x[0]), "section", "", v.replaceFirst("^section ", "").replaceFirst("^prc_", "").replace('_', ' ').trim(), 0, 0)); }
            if (k == null) continue;
            any = true;
            List<MidiFile.Key> stars = tr.all().stream().filter(q -> q.pitch() == 116).toList();
            for (MidiFile.Key key : tr.all()) for (int i = 0; i < 4; i++) {
                int fret = key.pitch() - (60 + i * 12);
                if (fret < 0 || fret > 4) continue;
                double ms = f.tempo.ms(key.start()), len = key.end() - key.start();
                part(s, DIFFS[i], k).notes.add(new Note(ms, fret, len > .34 && k != DRUMS ? f.tempo.ms(key.end()) - ms : 0, -1, stars.stream().anyMatch(q -> key.start() >= q.start() - .01 && key.start() < q.end()) ? Kind.GOLD : Kind.NORMAL));
            }
        }
        if (!any) return false;
        f.tempo.write(d.song, 0);
        join(d);
        done(s, d);
        return true;
    }

    /** Lyrics come a syllable at a time: show the whole line, from its first syllable on. */
    private static void join(Draft d) {
        d.song.lyrics.sort(java.util.Comparator.comparingDouble(l -> (double) l[0]));
        List<Object[]> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        double start = 0;
        boolean glue = true;
        for (Object[] l : d.song.lyrics) {
            String t = (String) l[1];
            if (t.equals("\n") || line.length() > 48 && !glue) {
                if (!line.isEmpty()) out.add(new Object[]{start, line.toString()});
                line.setLength(0);
                if (t.equals("\n")) { out.add(new Object[]{(double) l[0] + 400, ""}); continue; }
            }
            t = t.replaceAll("[#^*%$/§+]", "").trim();
            if (t.isEmpty()) continue;
            if (line.isEmpty()) start = (double) l[0]; else if (!glue) line.append(' ');
            glue = t.endsWith("-") || t.endsWith("=");
            line.append(glue ? t.substring(0, t.length() - 1) : t);
        }
        if (!line.isEmpty()) out.add(new Object[]{start, line.toString()});
        d.song.lyrics.clear();
        d.song.lyrics.addAll(out);
    }
    private CloneHero() {}
}
