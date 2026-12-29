package dev.rhythmmod.song.imports;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.rhythmmod.song.Charter;
import dev.rhythmmod.song.SynthTrack;
import dev.rhythmmod.song.Tempo;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** Written music, played by the mod's own synth: MusicXML (.musicxml .mxl), ABC notation (.abc), LMMS projects (.mmp .mmpz) and BeepBox songs (.json). */
final class Scores {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        for (String n : b.charts()) {
            if (taken.contains(n)) continue;
            String e = Bundle.ext(n);
            Importer.One r = switch (e) {
                case "musicxml" -> () -> musicXml(b, n, out);
                case "xml" -> has(b, n, "<score-partwise") ? () -> musicXml(b, n, out) : null;
                case "abc" -> () -> abc(b, n, out);
                case "mmp", "mmpz" -> () -> lmms(b, n, out);
                case "json" -> has(b, n, "\"BeepBox\"") || has(b, n, "\"JummBox\"") || has(b, n, "\"UltraBox\"") ? () -> beepBox(b, n, out) : null;
                default -> null;
            };
            if (r == null) continue;
            taken.add(n);
            Importer.attempt(n, problems, r);
        }
    }
    private static boolean has(Bundle b, String n, String s) { try { byte[] d = b.bytes(n); return new String(d, 0, Math.min(4000, d.length), java.nio.charset.StandardCharsets.ISO_8859_1).contains(s); } catch (java.io.IOException e) { return false; } }

    private static void done(Draft d, List<Draft> out, Map<String, SynthTrack> tracks, Map<String, String> names, Map<String, String> instruments) {
        tracks.forEach((k, t) -> { if (t.notes.isEmpty()) return; d.song.synth.add(t); Charter.partFrom(d.song, t, names.getOrDefault(k, Gm.name(t.program)), t.drums ? "drum_kit" : instruments.getOrDefault(k, Gm.instrument(t.program))); });
        Charter.finishParts(d.song);
        out.add(d);
    }

    // ---------------------------------------------------------------- XML

    /** Reads XML without following anything it points to. */
    private static Element xml(byte[] d) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setFeature("http://xml.org/sax/features/external-general-entities", false);
        f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        f.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setExpandEntityReferences(false);
        var p = f.newDocumentBuilder();
        p.setErrorHandler(null);
        return p.parse(new ByteArrayInputStream(d)).getDocumentElement();
    }
    private static List<Element> kids(Node e, String... names) {
        List<Element> l = new ArrayList<>();
        if (e == null) return l;
        for (Node k = e.getFirstChild(); k != null; k = k.getNextSibling()) if (k instanceof Element x) { if (names.length == 0) l.add(x); for (String n : names) if (x.getTagName().equalsIgnoreCase(n)) l.add(x); }
        return l;
    }
    private static Element kid(Node e, String n) { List<Element> l = kids(e, n); return l.isEmpty() ? null : l.get(0); }
    private static String text(Node e, String n, String d) { Element k = kid(e, n); return k == null || k.getTextContent().isBlank() ? d : k.getTextContent().trim(); }
    private static double num(Node e, String n, double d) { return Deltarune.num(text(e, n, ""), d); }
    private static double attr(Element e, String n, double d) { return e == null ? d : Deltarune.num(e.getAttribute(n), d); }

    private static void musicXml(Bundle b, String n, List<Draft> out) throws Exception {
        Element root = xml(b.bytes(n));
        if (!root.getTagName().equals("score-partwise")) throw new IllegalArgumentException("only partwise MusicXML can be imported");
        Draft d = new Draft("Sheet music");
        d.song.title = text(kid(root, "work"), "work-title", text(root, "movement-title", Fnf.nice(Bundle.stem(Bundle.base(n)))));
        for (Element c : kids(kid(root, "identification"), "creator")) if (d.song.artist.isEmpty() || c.getAttribute("type").equals("composer")) d.song.artist = c.getTextContent().trim();
        Map<String, String> names = new HashMap<>();
        Map<String, SynthTrack> tracks = new LinkedHashMap<>();
        for (Element p : kids(kid(root, "part-list"), "score-part")) {
            String id = p.getAttribute("id");
            SynthTrack t = new SynthTrack();
            Element m = kid(p, "midi-instrument");
            t.program = (int) Math.max(0, num(m, "midi-program", 1) - 1);
            t.drums = num(m, "midi-channel", 1) == 10 || text(p, "part-name", "").toLowerCase(Locale.ROOT).matches(".*(drum|percussion).*");
            tracks.put(id, t);
            names.put(id, text(p, "part-name", "Part"));
        }
        // which bars are played, repeats and endings included
        List<Element> parts = kids(root, "part");
        if (parts.isEmpty()) throw new IllegalArgumentException("no parts in it");
        List<Integer> order = repeats(kids(parts.get(0), "measure"));
        Tempo tempo = new Tempo();
        boolean anyTempo = false;
        Map<String, List<double[]>> found = new HashMap<>(); // beat, length, pitch
        for (Element part : parts) {
            List<Element> bars = kids(part, "measure");
            List<double[]> notes = found.computeIfAbsent(part.getAttribute("id"), k -> new ArrayList<>());
            Map<Integer, double[]> tied = new HashMap<>();
            double div = 1, barStart = 0, shift = 0;
            for (int bi : order) {
                if (bi >= bars.size()) continue;
                double at = barStart, end = barStart, last = barStart;
                for (Element e : kids(bars.get(bi))) switch (e.getTagName()) {
                    case "attributes" -> { div = Math.max(1, num(e, "divisions", div)); Element tr = kid(e, "transpose"); if (tr != null) shift = num(tr, "chromatic", 0) + 12 * num(tr, "octave-change", 0); }
                    case "backup" -> at -= num(e, "duration", 0) / div;
                    case "forward" -> { at += num(e, "duration", 0) / div; end = Math.max(end, at); }
                    case "sound", "direction" -> { Element s = e.getTagName().equals("sound") ? e : kid(e, "sound"); double q = attr(s, "tempo", 0); if (q > 0 && part == parts.get(0)) { tempo.bpm(at, q); anyTempo = true; } }
                    case "note" -> {
                        if (kid(e, "grace") != null) break;
                        double len = num(e, "duration", 0) / div, from = kid(e, "chord") != null ? last : at;
                        Element p = kid(e, "pitch"), u = kid(e, "unpitched");
                        if (p != null || u != null) {
                            int pitch = p != null ? (int) ("C D EF G A B".indexOf(text(p, "step", "C")) + num(p, "alter", 0) + 12 * (num(p, "octave", 4) + 1) + shift) : 38 + (int) num(u, "display-octave", 4) % 5 * 2;
                            boolean stop = false, start = false;
                            for (Element t : kids(e, "tie")) { stop |= t.getAttribute("type").equals("stop"); start |= t.getAttribute("type").equals("start"); }
                            double[] old = tied.get(pitch);
                            if (stop && old != null) old[1] = from + len - old[0]; else { old = new double[]{from, len, pitch}; notes.add(old); }
                            if (start) tied.put(pitch, old); else tied.remove(pitch);
                        }
                        if (kid(e, "chord") == null) { last = at; at += len; }
                        end = Math.max(end, at);
                    }
                    default -> { }
                }
                barStart = end;
            }
        }
        if (!anyTempo) tempo.bpm(0, 110);
        tempo.write(d.song, 0);
        found.forEach((id, l) -> { SynthTrack t = tracks.computeIfAbsent(id, k -> new SynthTrack()); for (double[] x : l) t.notes.add(new double[]{tempo.ms(x[0]), tempo.ms(x[0] + x[1]) - tempo.ms(x[0]), Math.max(0, Math.min(127, x[2])), .75}); });
        done(d, out, tracks, names, Map.of());
    }
    private static List<Integer> repeats(List<Element> bars) {
        List<Integer> o = new ArrayList<>();
        int from = 0, pass = 1;
        for (int i = 0; i < bars.size() && o.size() < 5000; i++) {
            boolean skip = false, back = false;
            double times = 2;
            for (Element l : kids(bars.get(i), "barline")) {
                Element r = kid(l, "repeat"), en = kid(l, "ending");
                if (r != null && r.getAttribute("direction").equals("forward") && from != i) { from = i; pass = 1; }
                if (r != null && r.getAttribute("direction").equals("backward")) { back = true; times = attr(r, "times", 2); }
                if (en != null && en.getAttribute("type").equals("start") && !List.of(en.getAttribute("number").split("[ ,]+")).contains(String.valueOf(pass))) skip = true;
            }
            if (skip) { // on to the end of this ending
                while (i < bars.size() && kids(bars.get(i), "barline").stream().noneMatch(l -> kid(l, "ending") != null && !kid(l, "ending").getAttribute("type").equals("start"))) i++;
                continue;
            }
            o.add(i);
            if (back) { if (pass < times) { pass++; i = from - 1; } else { pass = 1; from = i + 1; } }
        }
        return o;
    }

    private static void lmms(Bundle b, String n, List<Draft> out) throws Exception {
        byte[] raw = b.bytes(n);
        if (Bundle.ext(n).equals("mmpz")) {
            java.util.zip.InflaterInputStream in = new java.util.zip.InflaterInputStream(new ByteArrayInputStream(raw, 4, Math.max(0, raw.length - 4)));
            raw = in.readNBytes(200 << 20);
        }
        Element root = xml(raw);
        Element head = kid(root, "head"), song = kid(root, "song");
        Draft d = new Draft("LMMS");
        d.song.title = Fnf.nice(Bundle.stem(Bundle.base(n)));
        double bpm = attr(head, "bpm", 0);
        if (bpm <= 0) bpm = attr(kid(head, "bpm"), "value", 140);
        if (bpm <= 0) bpm = 140;
        d.song.timing.add(new double[]{0, bpm});
        double tick = 60000 / bpm / 48;
        Map<String, SynthTrack> tracks = new LinkedHashMap<>();
        Map<String, String> names = new HashMap<>();
        int k = 0;
        for (Element box : kids(song, "trackcontainer")) for (Element t : kids(box, "track")) {
            if (attr(t, "type", 0) != 0 || attr(t, "muted", 0) != 0) continue;
            Element inst = kid(t, "instrumenttrack");
            String name = t.getAttribute("name"), low = name.toLowerCase(Locale.ROOT);
            SynthTrack s = new SynthTrack();
            s.drums = low.matches(".*(drum|kick|snare|hat|clap|crash|tom|perc|cymbal|ride|shaker).*");
            int drum = low.contains("kick") ? 36 : low.contains("snare") || low.contains("clap") ? 38 : low.contains("hat") || low.contains("shaker") ? 42 : low.contains("crash") || low.contains("cymbal") ? 49 : low.contains("tom") ? 45 : -1;
            s.program = low.contains("bass") ? 38 : low.contains("piano") ? 0 : low.contains("pad") ? 89 : low.contains("string") ? 48 : low.contains("guitar") ? 27 : low.contains("bell") ? 14 : 81;
            double base = attr(inst, "basenote", 57);
            for (Element c : kids(t, "pattern", "midiclip")) {
                if (attr(c, "muted", 0) != 0) continue;
                double at = attr(c, "pos", 0);
                for (Element x : kids(c, "note")) {
                    double len = attr(x, "len", 48);
                    // LMMS counts from C0 = 0 with middle A = 57 (69 in MIDI)
                    s.notes.add(new double[]{(at + attr(x, "pos", 0)) * tick, (len > 0 ? len : 24) * tick, s.drums && drum > 0 ? drum : Math.max(0, Math.min(127, attr(x, "key", 57) + 12 + (57 - base))), Math.min(1, attr(x, "vol", 100) / 110)});
                }
            }
            String id = "t" + k++;
            // all the drum tracks are one drummer
            if (s.drums && tracks.containsKey("drums")) { tracks.get("drums").notes.addAll(s.notes); continue; }
            tracks.put(s.drums ? "drums" : id, s);
            names.put(s.drums ? "drums" : id, s.drums ? "Drums" : name.isBlank() ? "Track" : name);
        }
        done(d, out, tracks, names, Map.of());
    }

    // ---------------------------------------------------------------- BeepBox

    private static void beepBox(Bundle b, String n, List<Draft> out) throws Exception {
        JsonObject o = J.parse(b.text(n));
        Draft d = new Draft("BeepBox");
        d.song.title = J.str(o, "name", Fnf.nice(Bundle.stem(Bundle.base(n))));
        double bpm = Math.max(1, J.num(o, "beatsPerMinute", 150)), perBeat = Math.max(1, J.num(o, "ticksPerBeat", 4)), bar = J.num(o, "beatsPerBar", 8);
        d.song.timing.add(new double[]{0, bpm});
        double beat = 60000 / bpm;
        String keys = "C C#D D#E F F#G G#A A#B ", key = J.str(o, "key", "C").trim().replace('\u266F', '#');
        int shift = Math.max(0, keys.indexOf((key + " ").substring(0, 2)) / 2);
        Map<String, SynthTrack> tracks = new LinkedHashMap<>();
        Map<String, String> names = new HashMap<>();
        int k = 0;
        for (JsonElement ce : J.arr(o, "channels")) {
            JsonObject c = J.obj(ce);
            if (J.str(c, "type", "pitch").equals("mod")) continue;
            boolean drums = J.str(c, "type", "pitch").equals("drum");
            SynthTrack t = new SynthTrack();
            t.drums = drums;
            t.program = new int[]{80, 81, 38, 88, 11}[k % 5];
            JsonArray patterns = J.arr(c, "patterns"), seq = J.arr(c, "sequence");
            for (int i = 0; i < seq.size(); i++) {
                int p = (int) J.num(seq, i, 0);
                if (p <= 0 || p > patterns.size()) continue;
                for (JsonElement ne : J.arr(J.obj(patterns.get(p - 1)), "notes")) {
                    JsonArray pts = J.arr(J.obj(ne), "points");
                    if (pts.size() < 2) continue;
                    double from = J.num(J.obj(pts.get(0)), "tick", 0) / perBeat, to = J.num(J.obj(pts.get(pts.size() - 1)), "tick", 0) / perBeat;
                    for (JsonElement pe : J.arr(J.obj(ne), "pitches")) { double pitch = J.num(pe, 0); t.notes.add(new double[]{(i * bar + from) * beat, (to - from) * beat, drums ? new int[]{36, 36, 41, 45, 38, 38, 38, 42, 42, 46, 49, 49}[(int) Math.max(0, Math.min(11, pitch))] : Math.max(0, Math.min(127, pitch + shift + 12)), .75}); }
                }
            }
            tracks.put("c" + k, t);
            names.put("c" + k, drums ? "Drums" : "Channel " + (k + 1));
            k++;
        }
        done(d, out, tracks, names, Map.of());
    }

    // ---------------------------------------------------------------- ABC

    private static void abc(Bundle b, String n, List<Draft> out) throws Exception {
        // one file can hold many tunes, each starting with X:
        for (String tune : b.text(n).split("(?m)(?=^X:)")) if (tune.startsWith("X:")) out.add(tune(tune, Fnf.nice(Bundle.stem(Bundle.base(n)))));
    }
    private static double frac(String s, double d) { Matcher m = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)").matcher(s); return m.find() && Integer.parseInt(m.group(2)) > 0 ? Integer.parseInt(m.group(1)) / (double) Integer.parseInt(m.group(2)) : d; }
    private static Map<Character, Integer> signature(String k) {
        Matcher m = Pattern.compile("^\\s*([A-G])([#b]?)\\s*([A-Za-z]*)").matcher(k);
        Map<Character, Integer> o = new HashMap<>();
        if (!m.find()) return o;
        int fifths = "FCGDAEB".indexOf(m.group(1)) - 1 + (m.group(2).equals("#") ? 7 : m.group(2).equals("b") ? -7 : 0);
        String mode = (m.group(3) + "   ").substring(0, 3).toLowerCase(Locale.ROOT);
        fifths += switch (mode) { case "mix" -> -1; case "dor" -> -2; case "min", "m  ", "aeo" -> -3; case "phr" -> -4; case "loc" -> -5; case "lyd" -> 1; default -> 0; };
        for (int i = 0; i < Math.min(7, Math.abs(fifths)); i++) o.put(fifths > 0 ? "FCGDAEB".charAt(i) : "BEADGCF".charAt(i), fifths > 0 ? 1 : -1);
        return o;
    }
    private static Draft tune(String text, String name) {
        Draft d = new Draft("ABC tune");
        d.song.title = name;
        double unit = 0, meter = 1, bpm = 120;
        String key = "C";
        StringBuilder body = new StringBuilder();
        boolean in = false;
        for (String raw : text.lines().toList()) {
            String l = raw.replaceAll("(?<!\\\\)%.*$", "").trim();
            if (l.matches("^[A-Za-z]:.*") && !(in && l.startsWith("w:"))) {
                String v = l.substring(2).trim();
                switch (l.charAt(0)) {
                    case 'T' -> { if (d.song.title.equals(name)) d.song.title = v; }
                    case 'C' -> d.song.artist = v;
                    case 'M' -> { if (!in) meter = v.equals("C") || v.equals("C|") ? 1 : frac(v, 1); }
                    case 'L' -> { if (!in) unit = frac(v, .125); }
                    case 'Q' -> { Matcher q = Pattern.compile("(\\d+)\\s*$").matcher(v); double of = v.contains("=") ? frac(v, .25) : .25; if (q.find()) bpm = Integer.parseInt(q.group(1)) * of * 4; }
                    case 'K' -> { if (!in) { key = v; in = true; } }
                    case 'V' -> { if (in && body.toString().contains("|") && !v.startsWith("1")) body.append("\u0000"); }
                    default -> { }
                }
            } else if (in && !l.startsWith("w:")) body.append(l).append(' ');
        }
        if (unit == 0) unit = meter < .75 ? .0625 : .125;
        d.song.timing.add(new double[]{0, Math.max(20, Math.min(400, bpm))});
        double beat = 60000 / Math.max(20, Math.min(400, bpm));
        String music = body.toString().split("\u0000")[0].replaceAll("\"[^\"]*\"|![^!]*!|\\{[^}]*}|\\[[A-Za-z]:[^]]*]|\\\\", "");
        Map<Character, Integer> sig = signature(key);
        // repeats: write everything out first
        StringBuilder full = new StringBuilder();
        int from = 0;
        Matcher r = Pattern.compile(":\\|:?|::|\\|:").matcher(music);
        int at = 0;
        while (r.find()) {
            full.append(music, at, r.start()).append('|');
            if (!r.group().equals("|:")) {
                String sec = full.substring(from);
                int one = Math.max(sec.lastIndexOf("|1"), sec.lastIndexOf("[1"));
                full.append(one >= 0 ? sec.substring(0, one) + "|" : sec);
            }
            from = full.length();
            at = r.end();
        }
        full.append(music.substring(at));
        SynthTrack t = new SynthTrack();
        t.program = 73;
        Matcher m = Pattern.compile("(\\|)|\\((\\d)(?::\\d*){0,2}|(\\[)?((?:[\\^_=]*[A-Ga-gzx][,']*[\\d/]*)+)(])?([\\d]*/*\\d*)|([<>])|(-)").matcher(full.toString().replaceAll("[|\\[][12](?=[ \\w^_=(\\[])", "|"));
        Map<String, Integer> bar = new HashMap<>();
        double pos = 0, swing = 0, tuplet = 1;
        int left = 0;
        boolean tie = false;
        Pattern one = Pattern.compile("([\\^_=]*)([A-Ga-gzx])([,']*)(\\d*/*\\d*)");
        double[] lastNote = null;
        while (m.find()) {
            if (m.group(1) != null) { bar.clear(); continue; }
            if (m.group(2) != null) { left = Integer.parseInt(m.group(2)); tuplet = switch (left) { case 2 -> 1.5; case 3 -> 2 / 3.0; case 4 -> .75; case 6 -> 1 / 3.0; default -> 2.0 / Math.max(1, left); }; continue; }
            if (m.group(7) != null) { double s = m.group(7).equals(">") ? .5 : -.5; if (lastNote != null) { double x = lastNote[1] * s; lastNote[1] += x; pos += x; swing = -s; } continue; }
            if (m.group(8) != null) { tie = true; continue; }
            boolean chord = m.group(3) != null && m.group(5) != null;
            double cl = chord ? len(m.group(6)) : 1, longest = 0;
            Matcher x = one.matcher(m.group(4));
            while (x.find()) {
                double l = len(x.group(4)) * cl * unit * 4 * (left > 0 ? tuplet : 1);
                if (swing != 0) { l *= 1 + swing; swing = 0; }
                char c = x.group(2).charAt(0);
                if (c != 'z' && c != 'x') {
                    char up = Character.toUpperCase(c);
                    String acc = x.group(1), id = c + x.group(3);
                    if (!acc.isEmpty()) bar.put(id, acc.contains("=") ? 0 : acc.length() * (acc.charAt(0) == '^' ? 1 : -1));
                    int oct = 0;
                    for (char q : x.group(3).toCharArray()) oct += q == '\'' ? 1 : -1;
                    int pitch = 60 + "C D EF G A B".indexOf(up) + (Character.isLowerCase(c) ? 12 : 0) + 12 * oct + bar.getOrDefault(id, sig.getOrDefault(up, 0));
                    if (tie && lastNote != null && lastNote[2] == pitch) { lastNote[1] += l; tie = false; }
                    else { double[] note = {pos, l, pitch, .8}; t.notes.add(note); lastNote = note; tie = false; }
                } else lastNote = null;
                if (!chord) { pos += l; if (left > 0) left--; }
                longest = Math.max(longest, l);
            }
            if (chord) { pos += longest; if (left > 0) left--; }
        }
        for (double[] x : t.notes) { x[0] *= beat; x[1] *= beat * .95; }
        d.song.synth.add(t);
        Charter.partFrom(d.song, t, "Melody", "flute");
        return d;
    }
    private static double len(String s) {
        if (s == null || s.isEmpty()) return 1;
        int i = s.indexOf('/');
        if (i < 0) return Deltarune.num(s, 1);
        double a = i == 0 ? 1 : Deltarune.num(s.substring(0, i), 1);
        String r = s.substring(i).replace("/", "");
        return r.isEmpty() ? a / Math.pow(2, s.length() - i) : a / Math.max(1, Deltarune.num(r, 2));
    }
    private Scores() {}
}
