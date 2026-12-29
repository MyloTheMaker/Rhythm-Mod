package dev.rhythmmod.song.imports;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.rhythmmod.song.SynthTrack;
import dev.rhythmmod.song.Tempo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.w3c.dom.Element;

/** More written music: Guitar Pro 7/8 (.gp), MuseScore (.mscz .mscx), singing synths (.ust .ustx .svp .vsqx .vpr) and ringtones (.rtttl). */
final class Sheets {
    private record N(double beat, double len, int pitch, String word) {}
    private static final class Voice { String name = "Voice", instrument; int program = 54; boolean drums; final List<N> notes = new ArrayList<>(); }

    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        for (String n : b.charts()) {
            if (taken.contains(n)) continue;
            Importer.One r = switch (Bundle.ext(n)) {
                case "gpif" -> () -> guitarPro(b, n, out);
                case "mscx" -> () -> museScore(b, n, out);
                case "ust" -> () -> utau(b, n, out);
                case "ustx" -> () -> openUtau(b, n, out);
                case "svp" -> () -> synthV(b, n, out);
                case "vsqx" -> () -> vocaloid(b, n, out);
                case "rtttl", "rtx" -> () -> ringtone(b, n, out);
                case "json" -> Bundle.base(n).equals("sequence.json") && Scores.has(b, n, "\"masterTrack\"") || Scores.has(b, n, "\"vender\"") ? () -> vpr(b, n, out) : null;
                case "gp3", "gp4", "gp5", "gpx" -> () -> { throw new IllegalArgumentException("save it as .gp (Guitar Pro 7 or newer), MIDI or MusicXML first"); };
                default -> null;
            };
            if (r == null) continue;
            taken.add(n);
            Importer.attempt(n, problems, r);
        }
    }

    /** "mysong.gp/Content/score.gpif" is called mysong */
    private static String title(Bundle b, String n) { Matcher m = Pattern.compile("([^/]+)\\.(gp|mscz|vpr)/").matcher(n); return m.find() ? Fnf.nice(m.group(1)) : Bundle.base(n).equals("score.gpif") || Bundle.base(n).equals("sequence.json") ? b.name : Fnf.nice(Bundle.stem(Bundle.base(n))); }

    private static void finish(Draft d, List<Draft> out, Tempo t, List<Voice> voices) {
        t.write(d.song, 0);
        if (d.song.timing.isEmpty()) d.song.timing.add(new double[]{0, 120});
        Map<String, SynthTrack> tracks = new LinkedHashMap<>();
        Map<String, String> names = new HashMap<>(), inst = new HashMap<>();
        int k = 0;
        boolean sung = false;
        for (Voice v : voices) {
            if (v.notes.isEmpty()) continue;
            SynthTrack s = new SynthTrack();
            s.program = Math.max(0, Math.min(127, v.program));
            s.drums = v.drums;
            for (N x : v.notes) { double at = t.ms(x.beat); s.notes.add(new double[]{at, t.ms(x.beat + x.len) - at, Math.max(0, Math.min(127, x.pitch)), .8}); }
            String id = "v" + k++;
            tracks.put(id, s);
            names.put(id, v.name.isBlank() ? "Voice" : v.name);
            if (v.instrument != null) inst.put(id, v.instrument);
            if (!sung && v.notes.stream().anyMatch(x -> x.word != null)) { sung = true; words(d, t, v.notes); }
        }
        Scores.done(d, out, tracks, names, inst);
    }
    /** Puts syllables together into lines. */
    private static void words(Draft d, Tempo t, List<N> notes) {
        StringBuilder line = new StringBuilder();
        double from = 0, end = 0;
        int n = 0;
        for (N x : notes) {
            String w = x.word == null ? "" : x.word.trim();
            if (w.matches("[-+~ー]|R|") ) { end = Math.max(end, x.beat + x.len); continue; }
            if (n > 0 && (x.beat - end >= 1 || n >= 10)) { d.song.lyrics.add(new Object[]{t.ms(from), line.toString().trim()}); if (x.beat - end >= 3) d.song.lyrics.add(new Object[]{t.ms(end + 1), ""}); line.setLength(0); n = 0; }
            if (n++ == 0) from = x.beat;
            line.append(w).append(' ');
            end = x.beat + x.len;
        }
        if (n > 0) { d.song.lyrics.add(new Object[]{t.ms(from), line.toString().trim()}); d.song.lyrics.add(new Object[]{t.ms(end + 2), ""}); }
    }

    // ---------------------------------------------------------------- singing synths

    private static void utau(Bundle b, String n, List<Draft> out) throws Exception {
        Draft d = new Draft("UTAU");
        d.song.title = title(b, n);
        Tempo t = new Tempo();
        Voice v = new Voice();
        double at = 0;
        Map<String, String> now = new HashMap<>();
        List<String> lines = new ArrayList<>(b.text(n).lines().toList());
        lines.add("[#END]");
        for (String raw : lines) {
            String l = raw.trim();
            if (!l.startsWith("[")) { int i = l.indexOf('='); if (i > 0) now.put(l.substring(0, i), l.substring(i + 1)); continue; }
            if (now.containsKey("ProjectName") && !now.get("ProjectName").isBlank()) d.song.title = now.get("ProjectName");
            double q = Deltarune.num(now.getOrDefault("Tempo", "").replace(',', '.'), 0);
            if (q > 0) t.bpm(at, q);
            if (now.containsKey("Length")) {
                double len = Deltarune.num(now.get("Length"), 480) / 480;
                String w = now.getOrDefault("Lyric", "");
                if (!w.equalsIgnoreCase("R") && !w.isBlank()) v.notes.add(new N(at, len, (int) Deltarune.num(now.get("NoteNum"), 60), w.replaceAll("^[- ]+|^\\S+ (?=\\S)", "")));
                at += len;
            }
            now.clear();
        }
        v.instrument = "microphone";
        finish(d, out, t, List.of(v));
    }

    private static void openUtau(Bundle b, String n, List<Draft> out) throws Exception {
        Draft d = new Draft("OpenUtau");
        d.song.title = title(b, n);
        Tempo t = new Tempo();
        Map<Integer, Voice> voices = new java.util.TreeMap<>();
        String section = "";
        double part = 0, at = 0, len = 0, tempoAt = 0, plain = 120;
        int tone = 60, track = 0, notesIn = -1;
        String word = null;
        List<double[]> pending = new ArrayList<>(); // part start, then everything relative to it
        List<Object[]> notes = new ArrayList<>();
        for (String raw : b.text(n).lines().toList()) {
            if (raw.isBlank()) continue;
            int in = raw.length() - raw.stripLeading().length();
            String l = raw.trim();
            if (in == 0 && !l.startsWith("-")) { section = l.replaceAll(":.*", ""); if (section.equals("name")) { String v = val(l); if (!v.isBlank() && !v.equals("New Project")) d.song.title = v; } if (section.equals("bpm")) plain = Deltarune.num(val(l), 120); continue; }
            boolean item = l.startsWith("- ");
            if (item) l = l.substring(2).trim();
            if (section.equals("tempos")) { for (String p : l.replaceAll("[{}]", "").split(",")) { p = p.trim(); if (p.startsWith("position:")) tempoAt = Deltarune.num(val(p), 0) / 480; else if (p.startsWith("bpm:")) t.bpm(tempoAt, Deltarune.num(val(p), 120)); } continue; }
            if (!section.equals("voice_parts")) continue;
            if (item && in <= 2 && !l.startsWith("position:") || item && in == 0) { notesIn = -1; part = 0; track = 0; pending.add(new double[]{0, 0}); }
            if (l.startsWith("notes:")) { notesIn = in; continue; }
            if (notesIn >= 0 && !item && in <= notesIn) notesIn = -1;
            if (notesIn < 0) {
                if (pending.isEmpty()) continue;
                if (l.startsWith("position:")) pending.get(pending.size() - 1)[0] = Deltarune.num(val(l), 0) / 480;
                else if (l.startsWith("track_no:")) pending.get(pending.size() - 1)[1] = Deltarune.num(val(l), 0);
                continue;
            }
            if (item && in <= notesIn + 2 && l.startsWith("position:")) notes.add(new Object[]{pending.size() - 1, Deltarune.num(val(l), 0) / 480, 0.0, 60, null});
            if (notes.isEmpty()) continue;
            Object[] x = notes.get(notes.size() - 1);
            if (in <= notesIn + 2) { if (l.startsWith("duration:")) x[2] = Deltarune.num(val(l), 0) / 480; else if (l.startsWith("tone:")) x[3] = (int) Deltarune.num(val(l), 60); else if (l.startsWith("lyric:")) x[4] = val(l); }
        }
        for (Object[] x : notes) {
            double[] p = pending.get((int) x[0]);
            Voice v = voices.computeIfAbsent((int) p[1], k -> new Voice());
            v.name = "Voice " + ((int) p[1] + 1);
            v.instrument = "microphone";
            v.notes.add(new N(p[0] + (double) x[1], (double) x[2], (int) x[3], (String) x[4]));
        }
        if (t.bpmAt(0) == 120) t.bpm(0, plain);
        finish(d, out, t, new ArrayList<>(voices.values()));
    }
    private static String val(String l) { return l.substring(l.indexOf(':') + 1).trim().replaceAll("^['\"]|['\"]$", ""); }

    private static void synthV(Bundle b, String n, List<Draft> out) throws Exception {
        JsonObject o = J.parse(b.text(n));
        Draft d = new Draft("Synthesizer V");
        d.song.title = title(b, n);
        double q = 705600000.0;
        Tempo t = new Tempo();
        for (JsonElement e : J.arr(J.obj(o, "time"), "tempo")) t.bpm(J.num(J.obj(e), "position", 0) / q, J.num(J.obj(e), "bpm", 120));
        Map<String, JsonObject> library = new HashMap<>();
        for (JsonElement e : J.arr(o, "library")) library.put(J.str(J.obj(e), "uuid", ""), J.obj(e));
        List<Voice> l = new ArrayList<>();
        for (JsonElement te : J.arr(o, "tracks")) {
            JsonObject tr = J.obj(te);
            Voice v = new Voice();
            v.name = J.str(tr, "name", "Voice");
            v.instrument = "microphone";
            sv(v, J.obj(tr, "mainGroup"), J.obj(tr, "mainRef"), q);
            for (JsonElement g : J.arr(tr, "groups")) { JsonObject lib = library.get(J.str(J.obj(g), "groupID", "")); if (lib != null) sv(v, lib, J.obj(g), q); }
            v.notes.sort(java.util.Comparator.comparingDouble(N::beat));
            l.add(v);
        }
        finish(d, out, t, l);
    }
    private static void sv(Voice v, JsonObject group, JsonObject ref, double q) {
        for (JsonElement e : J.arr(group, "notes")) { JsonObject x = J.obj(e); v.notes.add(new N((J.num(x, "onset", 0) + J.num(ref, "blickOffset", 0)) / q, J.num(x, "duration", 0) / q, (int) (J.num(x, "pitch", 60) + J.num(ref, "pitchOffset", 0)), J.str(x, "lyrics", null))); }
    }

    private static double either(Element e, String a, String b, double d) { return Scores.num(e, a, Scores.num(e, b, d)); }
    private static void vocaloid(Bundle b, String n, List<Draft> out) throws Exception {
        Element r = Scores.xml(b.bytes(n)), m = Scores.kid(r, "masterTrack");
        Draft d = new Draft("VOCALOID");
        d.song.title = Scores.text(m, "seqName", title(b, n));
        if (d.song.title.equalsIgnoreCase("untitled")) d.song.title = title(b, n);
        double res = Math.max(1, Scores.num(m, "resolution", 480)), pre = Scores.num(m, "preMeasure", 0) * 4;
        Tempo t = new Tempo();
        for (Element e : Scores.kids(m, "tempo")) { double at = either(e, "posTick", "t", 0) / res - pre; t.bpm(Math.max(0, at), either(e, "bpm", "v", 12000) / 100); }
        List<Voice> l = new ArrayList<>();
        for (Element tr : Scores.kids(r, "vsTrack")) {
            Voice v = new Voice();
            v.name = Scores.text(tr, "trackName", Scores.text(tr, "name", "Voice"));
            v.instrument = "microphone";
            for (Element p : Scores.kids(tr, "musicalPart", "vsPart")) for (Element x : Scores.kids(p, "note"))
                v.notes.add(new N((either(p, "posTick", "t", 0) + either(x, "posTick", "t", 0)) / res - pre, either(x, "durTick", "dur", 0) / res, (int) either(x, "noteNum", "n", 60), Scores.text(x, "lyric", Scores.text(x, "y", null))));
            v.notes.removeIf(x -> x.beat < 0);
            l.add(v);
        }
        finish(d, out, t, l);
    }

    private static void vpr(Bundle b, String n, List<Draft> out) throws Exception {
        JsonObject o = J.parse(b.text(n));
        Draft d = new Draft("VOCALOID");
        d.song.title = J.str(o, "title", title(b, n));
        if (d.song.title.equalsIgnoreCase("untitled")) d.song.title = title(b, n);
        JsonObject tempo = J.obj(J.obj(o, "masterTrack"), "tempo");
        Tempo t = new Tempo();
        for (JsonElement e : J.arr(tempo, "events")) t.bpm(J.num(J.obj(e), "pos", 0) / 480, J.num(J.obj(e), "value", 12000) / 100);
        if (J.yes(J.obj(tempo, "global"), "isEnabled")) t.bpm(0, J.num(J.obj(tempo, "global"), "value", 12000) / 100);
        List<Voice> l = new ArrayList<>();
        for (JsonElement te : J.arr(o, "tracks")) {
            Voice v = new Voice();
            v.name = J.str(J.obj(te), "name", "Voice");
            v.instrument = "microphone";
            for (JsonElement pe : J.arr(J.obj(te), "parts")) for (JsonElement e : J.arr(J.obj(pe), "notes")) { JsonObject x = J.obj(e); v.notes.add(new N((J.num(J.obj(pe), "pos", 0) + J.num(x, "pos", 0)) / 480, J.num(x, "duration", 0) / 480, (int) J.num(x, "number", 60), J.str(x, "lyric", null))); }
            l.add(v);
        }
        finish(d, out, t, l);
    }

    private static void ringtone(Bundle b, String n, List<Draft> out) throws Exception {
        for (String line : b.text(n).lines().toList()) {
            String[] a = line.trim().split(":", 3);
            if (a.length < 3) continue;
            Draft d = new Draft("Ringtone");
            d.song.title = a[0].isBlank() ? title(b, n) : a[0].trim();
            Map<String, Double> def = new HashMap<>();
            for (String s : a[1].toLowerCase(Locale.ROOT).split(",")) { String[] k = s.split("="); if (k.length == 2) def.put(k[0].trim(), Deltarune.num(k[1], 0)); }
            Tempo t = new Tempo();
            t.bpm(0, def.getOrDefault("b", 63.0));
            Voice v = new Voice();
            v.name = "Ringtone"; v.program = 80; v.instrument = "keytar";
            double at = 0;
            Matcher m = Pattern.compile("(\\d*)([a-hp])(#?)(\\.?)(\\d?)(\\.?)").matcher(a[2].toLowerCase(Locale.ROOT).replace(" ", ""));
            while (m.find()) {
                double len = 4 / Math.max(1, m.group(1).isEmpty() ? def.getOrDefault("d", 4.0) : Deltarune.num(m.group(1), 4)) * (m.group(4).isEmpty() && m.group(6).isEmpty() ? 1 : 1.5);
                char c = m.group(2).charAt(0);
                if (c != 'p') v.notes.add(new N(at, len * .92, (int) (12 * ((m.group(5).isEmpty() ? def.getOrDefault("o", 6.0) : Deltarune.num(m.group(5), 5)) + 1)) + (c == 'h' ? 11 : "c d ef g a b".indexOf(c)) + (m.group(3).isEmpty() ? 0 : 1), null));
                at += len;
            }
            finish(d, out, t, List.of(v));
        }
    }

    // ---------------------------------------------------------------- Guitar Pro

    private static Map<String, Element> byId(Element root, String list, String one) { Map<String, Element> m = new HashMap<>(); for (Element e : Scores.kids(Scores.kid(root, list), one)) m.put(e.getAttribute("id"), e); return m; }
    private static double value(String s) { return switch (s) { case "Whole" -> 4; case "Half" -> 2; case "Eighth" -> .5; case "16th" -> .25; case "32nd" -> .125; case "64th" -> .0625; case "128th" -> .03125; default -> 1; }; }

    private static void guitarPro(Bundle b, String n, List<Draft> out) throws Exception {
        Element r = Scores.xml(b.bytes(n)), score = Scores.kid(r, "Score");
        Draft d = new Draft("Guitar Pro");
        d.song.title = Scores.text(score, "Title", title(b, n));
        d.song.artist = Scores.text(score, "Artist", "");
        Map<String, Element> bars = byId(r, "Bars", "Bar"), voices = byId(r, "Voices", "Voice"), beats = byId(r, "Beats", "Beat"), notes = byId(r, "Notes", "Note"), rhythms = byId(r, "Rhythms", "Rhythm");
        List<Voice> l = new ArrayList<>();
        List<int[]> tuning = new ArrayList<>();
        for (Element tr : Scores.kids(Scores.kid(r, "Tracks"), "Track")) {
            Voice v = new Voice();
            v.name = Scores.text(tr, "Name", "Track");
            String kind = Scores.text(Scores.kid(tr, "InstrumentSet"), "Type", "") + Scores.text(tr, "IconId", "");
            v.drums = kind.toLowerCase(Locale.ROOT).contains("drum") || Scores.num(Scores.kid(tr, "MidiConnection"), "PrimaryChannel", 0) == 9;
            Element sound = Scores.kid(Scores.kid(Scores.kid(tr, "Sounds"), "Sound"), "MIDI");
            v.program = (int) Scores.num(sound, "Program", 25);
            int[] tune = {40, 45, 50, 55, 59, 64};
            List<Element> props = new ArrayList<>(Scores.kids(Scores.kid(tr, "Properties"), "Property"));
            for (Element st : Scores.kids(Scores.kid(tr, "Staves"), "Staff")) props.addAll(Scores.kids(Scores.kid(st, "Properties"), "Property"));
            for (Element p : props) if (p.getAttribute("name").equals("Tuning") && Scores.kid(p, "Pitches") != null) tune = java.util.Arrays.stream(Scores.text(p, "Pitches", "").split("\\s+")).filter(x -> !x.isEmpty()).mapToInt(Integer::parseInt).toArray();
            tuning.add(tune);
            l.add(v);
        }
        List<Element> master = Scores.kids(Scores.kid(r, "MasterBars"), "MasterBar");
        List<Integer> order = new ArrayList<>();
        int from = 0, pass = 1;
        for (int i = 0; i < master.size() && order.size() < 5000; i++) {
            Element rep = Scores.kid(master.get(i), "Repeat");
            String alt = Scores.text(master.get(i), "AlternateEndings", "");
            if (rep != null && rep.getAttribute("start").equals("true") && from != i) { from = i; pass = 1; }
            if (alt.isEmpty() || List.of(alt.split("\\s+")).contains(String.valueOf(pass))) order.add(i);
            else if (rep == null || !rep.getAttribute("end").equals("true")) continue;
            if (rep != null && rep.getAttribute("end").equals("true")) { if (pass < Math.max(2, Scores.attr(rep, "count", 2))) { pass++; i = from - 1; } else { pass = 1; from = i + 1; } }
        }
        Tempo t = new Tempo();
        List<double[]> marks = new ArrayList<>();
        for (Element a : Scores.kids(Scores.kid(Scores.kid(r, "MasterTrack"), "Automations"), "Automation")) if (Scores.text(a, "Type", "").equals("Tempo")) { String[] v = Scores.text(a, "Value", "120 2").split("\\s+"); marks.add(new double[]{Scores.num(a, "Bar", 0), Scores.num(a, "Position", 0), Deltarune.num(v[0], 120) * (v.length > 1 ? switch (v[1]) { case "1" -> .5; case "3" -> 1.5; case "4" -> 2; case "5" -> 3; default -> 1; } : 1)}); }
        double at = 0;
        Map<String, Integer> lastTied = new HashMap<>();
        for (int i : order) {
            Element mb = master.get(i);
            String[] time = Scores.text(mb, "Time", "4/4").split("/"), ids = Scores.text(mb, "Bars", "").split("\\s+");
            double size = 4 * Deltarune.num(time[0], 4) / Math.max(1, Deltarune.num(time.length > 1 ? time[1] : "4", 4));
            for (double[] m : marks) if (m[0] == i) t.bpm(at + m[1] * size, m[2]);
            for (int k = 0; k < l.size() && k < ids.length; k++) {
                Element bar = bars.get(ids[k]);
                for (String vi : Scores.text(bar, "Voices", "").split("\\s+")) {
                    Element voice = voices.get(vi);
                    if (voice == null) continue;
                    double pos = at;
                    for (String be : Scores.text(voice, "Beats", "").split("\\s+")) {
                        Element beat = beats.get(be);
                        if (beat == null) continue;
                        Element ref = Scores.kid(beat, "Rhythm"), rh = ref == null ? null : rhythms.get(ref.getAttribute("ref"));
                        double len = value(Scores.text(rh, "NoteValue", "Quarter"));
                        Element dot = Scores.kid(rh, "AugmentationDot"), tup = Scores.kid(rh, "PrimaryTuplet");
                        if (dot != null) len *= Scores.attr(dot, "count", 1) >= 2 ? 1.75 : 1.5;
                        if (tup != null) len *= Scores.attr(tup, "den", Scores.num(tup, "Den", 2)) / Math.max(1, Scores.attr(tup, "num", Scores.num(tup, "Num", 3)));
                        if (Scores.kid(beat, "GraceNotes") != null) continue;
                        for (String ni : Scores.text(beat, "Notes", "").split("\\s+")) {
                            Element note = notes.get(ni);
                            if (note == null) continue;
                            int string = -1, fret = -1, midi = -1;
                            for (Element p : Scores.kids(Scores.kid(note, "Properties"), "Property")) switch (p.getAttribute("name")) { case "String" -> string = (int) Scores.num(p, "String", 0); case "Fret" -> fret = (int) Scores.num(p, "Fret", 0); case "Midi" -> midi = (int) Scores.num(p, "Number", -1); default -> { } }
                            int[] tune = tuning.get(k);
                            if (midi < 0 && fret >= 0) midi = (string >= 0 && string < tune.length ? tune[string] : 52) + fret;
                            if (midi < 0) midi = (int) Scores.num(note, "InstrumentArticulation", 0) == 0 ? 36 : 38;
                            Element tie = Scores.kid(note, "Tie");
                            Voice v = l.get(k);
                            String key = k + ":" + midi;
                            if (tie != null && tie.getAttribute("destination").equals("true") && lastTied.containsKey(key)) { int q = lastTied.get(key); N old = v.notes.get(q); v.notes.set(q, new N(old.beat, pos + len - old.beat, old.pitch, null)); }
                            else { lastTied.put(key, v.notes.size()); v.notes.add(new N(pos, len * .95, midi, null)); }
                        }
                        pos += len;
                    }
                }
            }
            at += size;
        }
        if (marks.isEmpty()) t.bpm(0, 120);
        finish(d, out, t, l);
    }

    // ---------------------------------------------------------------- MuseScore

    private static void museScore(Bundle b, String n, List<Draft> out) throws Exception {
        if (Bundle.dir(n).toLowerCase(Locale.ROOT).contains("excerpts/")) return; // single parts of the same piece
        Element root = Scores.xml(b.bytes(n)), score = Scores.kid(root, "Score");
        if (score == null) score = root;
        Draft d = new Draft("MuseScore");
        d.song.title = title(b, n);
        for (Element m : Scores.kids(score, "metaTag")) { String v = m.getTextContent().trim(); if (v.isEmpty()) continue; if (m.getAttribute("name").equals("workTitle")) d.song.title = v; else if (m.getAttribute("name").equals("composer")) d.song.artist = v; }
        Map<String, Voice> staves = new LinkedHashMap<>();
        List<Voice> l = new ArrayList<>();
        for (Element p : Scores.kids(score, "Part")) {
            Voice v = new Voice();
            Element i = Scores.kid(p, "Instrument");
            v.name = Scores.text(p, "trackName", Scores.text(i, "longName", "Part"));
            v.drums = Scores.num(i, "useDrumset", 0) == 1;
            v.program = 0;
            for (Element c : Scores.kids(i, "Channel")) { Element g = Scores.kid(c, "program"); if (g != null) { v.program = (int) Scores.attr(g, "value", 0); break; } }
            for (Element s : Scores.kids(p, "Staff")) staves.put(s.getAttribute("id"), v);
            l.add(v);
        }
        Tempo t = new Tempo();
        boolean any = false;
        List<Element> list = Scores.kids(score, "Staff");
        List<Integer> order = new ArrayList<>();
        if (!list.isEmpty()) {
            List<Element> ms = Scores.kids(list.get(0), "Measure");
            int from = 0, pass = 1;
            for (int i = 0; i < ms.size() && order.size() < 5000; i++) {
                if (Scores.kid(ms.get(i), "startRepeat") != null && from != i) { from = i; pass = 1; }
                order.add(i);
                if (Scores.kid(ms.get(i), "endRepeat") != null) { if (pass < Math.max(2, Scores.num(ms.get(i), "endRepeat", 2))) { pass++; i = from - 1; } else { pass = 1; from = i + 1; } }
            }
        }
        boolean lead = true;
        for (Element st : list) {
            // files with one staff per part number them 1, 2, 3 in order, whatever the parts say
            Voice v = staves.getOrDefault(st.getAttribute("id"), l.isEmpty() ? null : l.get(Math.min(l.size() - 1, list.indexOf(st))));
            if (v == null) continue;
            List<Element> ms = Scores.kids(st, "Measure");
            double at = 0, size = 4;
            double[] sizes = new double[ms.size()];
            for (int i = 0; i < sizes.length; i++) {
                List<Element> look = new ArrayList<>(Scores.kids(ms.get(i), "TimeSig"));
                for (Element vo : Scores.kids(ms.get(i), "voice")) look.addAll(Scores.kids(vo, "TimeSig"));
                for (Element s : look) size = 4 * Scores.num(s, "sigN", 4) / Math.max(1, Scores.num(s, "sigD", 4));
                String own = ms.get(i).getAttribute("len");
                sizes[i] = own.contains("/") ? 4 * Deltarune.num(own.split("/")[0], 4) / Math.max(1, Deltarune.num(own.split("/")[1], 4)) : size;
            }
            Map<Integer, Integer> tied = new HashMap<>();
            for (int i : order) {
                if (i >= ms.size()) break;
                List<Element> vs = Scores.kids(ms.get(i), "voice");
                for (Element vo : vs.isEmpty() ? List.of(ms.get(i)) : vs) {
                    double pos = at, ratio = 1;
                    for (Element e : Scores.kids(vo)) switch (e.getTagName()) {
                        case "Tempo" -> { if (lead) { t.bpm(pos, Scores.num(e, "tempo", 2) * 60); any = true; } }
                        case "Tuplet" -> ratio = Scores.num(e, "normalNotes", 2) / Math.max(1, Scores.num(e, "actualNotes", 3));
                        case "endTuplet" -> ratio = 1;
                        case "location" -> { String[] f = Scores.text(e, "fractions", "0/1").split("/"); pos += 4 * Deltarune.num(f[0], 0) / Math.max(1, Deltarune.num(f.length > 1 ? f[1] : "1", 1)); }
                        case "Chord", "Rest" -> {
                            if (Scores.kid(e, "acciaccatura") != null || Scores.kid(e, "appoggiatura") != null || Scores.kid(e, "grace16") != null || Scores.kid(e, "grace8after") != null) break;
                            String kind = Scores.text(e, "durationType", "quarter");
                            double len = switch (kind) { case "measure" -> sizes[i]; case "whole" -> 4; case "half" -> 2; case "eighth" -> .5; case "16th" -> .25; case "32nd" -> .125; case "64th" -> .0625; case "breve" -> 8; default -> 1; };
                            double dots = Scores.num(e, "dots", 0);
                            len *= (dots >= 2 ? 1.75 : dots == 1 ? 1.5 : 1) * ratio;
                            if (e.getTagName().equals("Chord")) for (Element x : Scores.kids(e, "Note")) {
                                int pitch = (int) Scores.num(x, "pitch", 60);
                                boolean back = Scores.kid(x, "endSpanner") != null, on = Scores.kid(x, "Tie") != null;
                                for (Element s : Scores.kids(x, "Spanner")) if (s.getAttribute("type").equals("Tie")) { back |= Scores.kid(s, "prev") != null; on |= Scores.kid(s, "next") != null; }
                                Integer old = tied.get(pitch);
                                if (back && old != null) { N o = v.notes.get(old); v.notes.set(old, new N(o.beat, pos + len - o.beat, o.pitch, null)); } else { old = v.notes.size(); v.notes.add(new N(pos, len * .96, pitch, null)); }
                                if (on) tied.put(pitch, old); else tied.remove(pitch);
                            }
                            pos += len;
                        }
                        default -> { }
                    }
                }
                at += sizes[i];
            }
            lead = false;
        }
        if (!any) t.bpm(0, 120);
        finish(d, out, t, l);
    }
    private Sheets() {}
}
