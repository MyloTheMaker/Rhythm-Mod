package dev.rhythmmod.song.imports;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Charter;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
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

/**
 * Charts of other rhythm games: Taiko (.tja), DWI, Pump it Up (.ucs), K-Shoot Mania (.ksh), Arcaea (.aff), Chunithm and Project Sekai (.sus),
 * A Dance of Fire and Ice (.adofai), Phigros (official and Re:PhiEdit .json), Trombone Champ (.tmb) and Sound Space (.txt).
 */
final class Arcade {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        Map<String, Draft> songs = new LinkedHashMap<>();
        for (String n : b.charts()) {
            if (taken.contains(n)) continue;
            Importer.One r = switch (Bundle.ext(n)) {
                case "tja" -> () -> tja(b, n, songs);
                case "dwi" -> () -> dwi(b, n, songs);
                case "ucs" -> () -> ucs(b, n, songs);
                case "ksh" -> () -> ksh(b, n, songs);
                case "aff" -> () -> aff(b, n, songs);
                case "sus" -> () -> sus(b, n, songs);
                case "adofai" -> () -> adofai(b, n, songs);
                case "tmb" -> () -> trombone(b, n, songs);
                case "json", "pec" -> phigros(b, n) ? () -> phi(b, n, songs) : null;
                case "txt" -> space(b, n) ? () -> soundSpace(b, n, songs) : null;
                default -> null;
            };
            if (r == null) continue;
            taken.add(n);
            Importer.attempt(n, problems, r);
        }
        for (Draft d : songs.values()) {
            Sorting.byCount(d.song);
            if (d.song.stems.isEmpty() && d.song.synth.isEmpty()) d.notes.add(d.song.title + " needs its music beside the chart");
            out.add(d);
        }
    }

    static Draft song(Map<String, Draft> m, String key, String source) { return m.computeIfAbsent(key, k -> new Draft(source)); }
    static void put(Draft d, String diff, Part p, double speed) {
        Chart c = new Chart();
        c.speed = speed;
        c.add(p);
        if (diff.isBlank()) diff = "normal";
        while (d.song.charts.containsKey(diff)) diff += "'";
        d.song.charts.put(diff, c);
    }
    static Part player(String instrument) { return new Part("main", "Player", instrument); }
    static String or(String a, String b) { return a == null || a.isBlank() ? b : a.trim(); }
    static double num(String s, double d) { return Deltarune.num(s, d); }

    // ---------------------------------------------------------------- Taiko

    private static void tja(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Draft d = song(songs, n, "Taiko");
        Map<String, String> head = new HashMap<>();
        List<String> bar = new ArrayList<>(), cmds = new ArrayList<>();
        Tempo tempo = null;
        Part p = null;
        double ms = 0, bpm = 120, measure = 4, hold = -1;
        int roll = 0, last = -1;
        boolean skip = false, on = false;
        for (String raw : b.text(n).lines().toList()) {
            String l = raw.replaceAll("//.*$", "").trim();
            if (l.isEmpty()) continue;
            String up = l.toUpperCase(Locale.ROOT);
            if (!on) {
                if (up.startsWith("#START")) {
                    if (up.contains("P2")) { skip = true; }
                    on = true;
                    p = player("drum_kit");
                    bpm = num(head.get("BPM"), 120); measure = 4; ms = -num(head.get("OFFSET"), 0) * 1000;
                    hold = -1; bar.clear(); cmds.clear();
                    if (d.song.timing.isEmpty()) d.song.timing.add(new double[]{ms, bpm});
                } else { int i = l.indexOf(':'); if (i > 0) head.put(up.substring(0, i).trim(), l.substring(i + 1).trim()); }
                continue;
            }
            if (up.startsWith("#END") && !up.startsWith("#ENDIF")) {
                on = false;
                if (!skip) {
                    String c = or(head.get("COURSE"), "oni").toLowerCase(Locale.ROOT);
                    c = switch (c) { case "0" -> "easy"; case "1" -> "normal"; case "2" -> "hard"; case "3" -> "oni"; case "4", "edit" -> "ura"; default -> c; };
                    put(d, c, p, 1.6);
                }
                skip = false;
                continue;
            }
            // songs that branch: take the hardest way through
            if (up.startsWith("#BRANCHSTART") || up.startsWith("#N") && up.length() == 2 || up.startsWith("#E") && up.length() == 2) { bar.add("skip"); continue; }
            if (up.equals("#M") || up.equals("#BRANCHEND")) { bar.remove("skip"); bar.remove("skip"); bar.remove("skip"); continue; }
            if (bar.contains("skip")) continue;
            if (up.startsWith("#")) { cmds.add(cmds.stream().filter(x -> !x.startsWith("@")).count() + "|" + bar.stream().mapToInt(String::length).sum() + "|" + up); if (!up.startsWith("#BPMCHANGE") && !up.startsWith("#MEASURE") && !up.startsWith("#DELAY") && !up.startsWith("#GOGO")) cmds.remove(cmds.size() - 1); continue; }
            int comma = l.indexOf(',');
            bar.add((comma < 0 ? l : l.substring(0, comma)).replaceAll("[^0-9A-Ga-g]", ""));
            if (comma < 0) continue;
            String notes = String.join("", bar);
            int len = Math.max(1, notes.length());
            int ci = 0;
            for (int i = 0; i <= len; i++) {
                while (ci < cmds.size() && (Integer.parseInt(cmds.get(ci).split("\\|")[1]) <= i || i == len)) {
                    String c = cmds.get(ci++).split("\\|", 3)[2], v = c.substring(c.indexOf(' ') + 1).trim();
                    if (c.startsWith("#BPMCHANGE")) { bpm = Math.max(1, num(v, bpm)); if (d.song.charts.isEmpty()) d.song.timing.add(new double[]{ms, bpm}); }
                    else if (c.startsWith("#DELAY")) ms += num(v, 0) * 1000;
                    else if (c.startsWith("#GOGO")) { if (d.song.charts.isEmpty()) d.song.cues.add(new Cue(ms, "kiai", c.startsWith("#GOGOSTART") ? 1 : 0, 0)); }
                    else { String[] f = v.split("/"); if (f.length == 2 && num(f[1], 0) > 0) measure = 4 * num(f[0], 4) / num(f[1], 4); }
                }
                if (i == len) break;
                char c = i < notes.length() ? notes.charAt(i) : '0';
                switch (c) {
                    case '1' -> last = add(p, ms, last == 1 ? 2 : 1);
                    case '2' -> last = add(p, ms, last == 0 ? 3 : 0);
                    case '3', 'A', 'a' -> { add(p, ms, 1); last = add(p, ms, 2); }
                    case '4', 'B', 'b' -> { add(p, ms, 0); last = add(p, ms, 3); }
                    case '5', '6', '7', '9' -> { hold = ms; roll = c == '7' || c == '9' ? 1 : 2; }
                    case '8' -> { if (hold >= 0) { p.notes.add(new Note(hold, roll, ms - hold, -1)); hold = -1; last = roll; } }
                    default -> { }
                }
                ms += measure * 60000 / bpm / len;
            }
            bar.clear();
            cmds.clear();
        }
        d.song.title = or(head.get("TITLEEN"), or(head.get("TITLE"), b.name));
        if (num(head.get("DEMOSTART"), 0) > 0) d.song.preview = num(head.get("DEMOSTART"), 0) * 1000;
        d.song.artist = or(head.get("SUBTITLE"), "").replaceFirst("^(--|\\+\\+)", "");
        String a = b.find(n, head.get("WAVE"));
        d.stem(a != null ? a : b.music(n), null);
    }
    private static int add(Part p, double ms, int lane) { p.notes.add(new Note(ms, lane, 0, -1)); return lane; }

    // ---------------------------------------------------------------- DWI

    private static void dwi(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        if (b.only == null && (b.has(Bundle.stem(n) + ".sm") || b.has(Bundle.stem(n) + ".ssc"))) return;
        Draft d = song(songs, n, "Dance With Intensity");
        String text = b.text(n).replaceAll("//[^\n]*", "");
        Map<String, String> head = new HashMap<>();
        List<String[]> charts = new ArrayList<>();
        Matcher m = Pattern.compile("#([A-Za-z]+):([^;]*);").matcher(text);
        while (m.find()) { String k = m.group(1).toUpperCase(Locale.ROOT); if (k.equals("SINGLE") || k.equals("SOLO")) { String[] f = m.group(2).split(":"); if (f.length >= 3) charts.add(f); } else head.put(k, m.group(2).trim()); }
        Tempo t = new Tempo();
        t.bpm(0, num(head.get("BPM"), 120));
        for (String c : or(head.get("CHANGEBPM"), "").split(",")) { String[] a = c.split("="); if (a.length == 2) t.bpm(num(a[0], 0) / 4, num(a[1], 0)); }
        for (String c : or(head.get("FREEZE"), "").split(",")) { String[] a = c.split("="); if (a.length == 2) t.stop(num(a[0], 0) / 4, num(a[1], 0)); }
        double off = num(head.get("GAP"), 0);
        t.write(d.song, off);
        d.song.title = or(head.get("TITLE"), b.name);
        d.song.artist = or(head.get("ARTIST"), "");
        String a = b.find(n, head.get("FILE"));
        d.stem(a != null ? a : b.music(n), null);
        int[][] pads = {{}, {0, 1}, {1}, {1, 3}, {0}, {}, {3}, {0, 2}, {2}, {2, 3}};
        for (String[] c : charts) {
            Part p = player("launchpad");
            double beat = 0, step = .5;
            double[] held = {-1, -1, -1, -1};
            boolean hold = false, group = false;
            double lastBeat = 0;
            for (char ch : c[2].replaceAll("\\s", "").toCharArray()) {
                switch (ch) {
                    case '(' -> step = .25; case '[' -> step = 1 / 6.0; case '{' -> step = 1 / 16.0; case '`' -> step = 1 / 48.0;
                    case ')', ']', '}', '\'' -> step = .5;
                    case '<' -> group = true;
                    case '>' -> { group = false; beat += step; }
                    case '!' -> hold = true;
                    default -> {
                        int[] pad = ch >= '0' && ch <= '9' ? pads[ch - '0'] : ch == 'A' ? new int[]{1, 2} : ch == 'B' ? new int[]{0, 3} : null;
                        if (pad == null) { hold = false; continue; }
                        if (hold) { for (int x : pad) { double from = t.ms(lastBeat) + off; int l = x; p.notes.removeIf(q -> q.time() == from && q.lane() == l); held[x] = lastBeat; } hold = false; continue; }
                        for (int x : pad) {
                            if (held[x] >= 0) { double from = t.ms(held[x]) + off; p.notes.add(new Note(from, x, t.ms(beat) + off - from, -1)); held[x] = -1; }
                            else p.notes.add(new Note(t.ms(beat) + off, x, 0, -1));
                        }
                        lastBeat = beat;
                        if (!group) beat += step;
                    }
                }
            }
            put(d, c[0].trim().toLowerCase(Locale.ROOT), p, 1.5);
        }
    }

    // ---------------------------------------------------------------- Pump it Up

    private static void ucs(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Draft d = song(songs, Bundle.dir(n) + Bundle.stem(Bundle.base(n)).replaceFirst("(?i)[ _-]?[sd]\\d+$", ""), "Pump It Up");
        double bpm = 120, split = 2, ms = 0;
        boolean start = d.song.timing.isEmpty(), first = true;
        double[] held = new double[10];
        java.util.Arrays.fill(held, -1);
        Part p = player("launchpad");
        int lanes = 5;
        for (String raw : b.text(n).lines().toList()) {
            String l = raw.trim();
            if (l.startsWith(":")) {
                String[] a = l.substring(1).split("=", 2);
                if (a.length < 2) continue;
                switch (a[0].toLowerCase(Locale.ROOT)) {
                    case "bpm" -> { bpm = Math.max(1, num(a[1], bpm)); if (start) d.song.timing.add(new double[]{ms, bpm}); }
                    case "delay" -> { if (first) { ms = num(a[1], 0); first = false; if (start && !d.song.timing.isEmpty()) d.song.timing.get(0)[0] = ms; } }
                    case "split" -> split = Math.max(1, num(a[1], split));
                    case "mode" -> { if (a[1].toLowerCase(Locale.ROOT).startsWith("d")) lanes = 10; }
                    default -> { }
                }
                continue;
            }
            if (l.length() < 5) continue;
            for (int i = 0; i < l.length() && i < 10; i++) switch (l.charAt(i)) {
                case 'X' -> p.notes.add(new Note(ms, i, 0, -1));
                case 'M' -> held[i] = ms;
                case 'W' -> { if (held[i] >= 0) { p.notes.add(new Note(held[i], i, ms - held[i], -1)); held[i] = -1; } }
                default -> { }
            }
            ms += 60000 / bpm / split;
        }
        d.song.title = Fnf.nice(Bundle.stem(Bundle.base(n)));
        d.stem(b.music(n), null);
        put(d, lanes == 10 ? "double" : "single", p.lanes(lanes), 1.8);
    }

    // ---------------------------------------------------------------- K-Shoot Mania

    private static void ksh(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Map<String, String> head = new HashMap<>();
        List<List<String>> bars = new ArrayList<>();
        List<String> cur = null;
        for (String raw : b.text(n).lines().toList()) {
            String l = raw.trim();
            if (l.startsWith("//") || l.isEmpty()) continue;
            if (l.startsWith("--")) { cur = new ArrayList<>(); bars.add(cur); continue; }
            if (cur == null) { int i = l.indexOf('='); if (i > 0) head.put(l.substring(0, i), l.substring(i + 1)); } else cur.add(l);
        }
        String music = or(head.get("m"), "").split(";")[0];
        Draft d = song(songs, Bundle.dir(n) + music, "K-Shoot Mania");
        double bpm = num(or(head.get("t"), "120").split("-")[0], 120), ms = -num(head.get("o"), 0), beats = 4;
        boolean first = d.song.timing.isEmpty();
        if (first) { d.song.timing.add(new double[]{ms, bpm}); d.song.title = or(head.get("title"), b.name); d.song.artist = or(head.get("artist"), ""); String a = b.find(n, music); d.stem(a != null ? a : b.music(n), null); }
        Part p = player("dj_deck").lanes(6);
        double[] held = new double[6];
        java.util.Arrays.fill(held, -1);
        int[] at = {1, 2, 3, 4, 0, 5}; // four buttons in the middle, the two long ones outside
        Pattern row = Pattern.compile("^[0-9A-Za-z]{4}\\|.{2}\\|.*");
        for (List<String> bar : bars) {
            long rows = bar.stream().filter(l -> row.matcher(l).matches()).count();
            for (String l : bar) {
                if (row.matcher(l).matches()) {
                    String keys = l.substring(0, 4) + l.substring(5, 7);
                    for (int i = 0; i < 6; i++) {
                        char c = keys.charAt(i);
                        boolean chip = i < 4 ? c == '1' : c == '2', lng = c != '0' && !chip;
                        if (lng) { if (held[i] < 0) held[i] = ms; } else if (held[i] >= 0) { p.notes.add(new Note(held[i], at[i], ms - held[i], -1)); held[i] = -1; }
                        if (chip) p.notes.add(new Note(ms, at[i], 0, -1));
                    }
                    ms += beats * 60000 / bpm / Math.max(1, rows);
                } else if (l.startsWith("t=")) { bpm = Math.max(1, num(l.substring(2), bpm)); if (first) d.song.timing.add(new double[]{ms, bpm}); }
                else if (l.startsWith("beat=")) { String[] f = l.substring(5).split("/"); if (f.length == 2 && num(f[1], 0) > 0) beats = 4 * num(f[0], 4) / num(f[1], 4); }
            }
        }
        put(d, or(head.get("difficulty"), "normal") + (head.containsKey("level") ? " " + head.get("level") : ""), p, 1.8);
    }

    // ---------------------------------------------------------------- Arcaea

    private static void aff(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Draft d = song(songs, Bundle.dir(n), "Arcaea");
        double off = 0;
        Part p = player("piano");
        boolean first = d.song.timing.isEmpty();
        String t = b.text(n);
        for (String raw : t.lines().toList()) {
            String l = raw.trim();
            if (l.startsWith("AudioOffset:")) { off = num(l.substring(12), 0); continue; }
            String[] a = l.replaceAll("^[a-z]*\\(|\\).*$", "").split(",");
            if (l.startsWith("timing(") && a.length >= 2 && num(a[1], 0) != 0) { if (first) d.song.timing.add(new double[]{num(a[0], 0) + off, Math.abs(num(a[1], 120))}); }
            else if (l.matches("\\(\\d+,\\d+\\);.*")) p.notes.add(new Note(num(a[0], 0) + off, lane4(num(a[1], 1) - 1), 0, -1));
            else if (l.startsWith("hold(") && a.length >= 3) p.notes.add(new Note(num(a[0], 0) + off, lane4(num(a[2], 1) - 1), num(a[1], 0) - num(a[0], 0), -1));
            else if (l.startsWith("arc(") && a.length >= 4) {
                double t0 = num(a[0], 0), t1 = num(a[1], 0), x0 = num(a[2], 0), x1 = num(a[3], 0);
                Matcher m = Pattern.compile("(?:arctap|at)\\((-?\\d+)").matcher(l);
                while (m.find()) { double at = num(m.group(1), 0), x = t1 > t0 ? x0 + (x1 - x0) * (at - t0) / (t1 - t0) : x0; p.notes.add(new Note(at + off, lane4(Math.floor((x + .5) * 2)), 0, -1)); }
            }
        }
        d.song.title = b.name.matches("\\d+") || Bundle.dir(n).isEmpty() ? b.name : Fnf.nice(Bundle.base(Bundle.dir(n).replaceAll("/$", "")));
        String m = b.find(n, "base.ogg");
        d.stem(m != null ? m : b.music(n), null);
        put(d, switch (Bundle.stem(Bundle.base(n))) { case "0" -> "past"; case "1" -> "present"; case "2" -> "future"; case "3" -> "beyond"; case "4" -> "eternal"; default -> Bundle.stem(Bundle.base(n)); }, p, 1.8);
    }
    static int lane4(double x) { return (int) Math.max(0, Math.min(3, x)); }

    // ---------------------------------------------------------------- Chunithm, Project Sekai

    private static void sus(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Map<String, String> head = new HashMap<>(), bpms = new HashMap<>();
        Map<Integer, Double> bars = new java.util.TreeMap<>();
        List<String[]> data = new ArrayList<>();
        int base = 0, last = 0;
        for (String raw : b.text(n).lines().toList()) {
            String l = raw.trim();
            if (!l.startsWith("#")) continue;
            Matcher m = Pattern.compile("^#(\\d{3})(\\w{2,3}):\\s*(.*)$").matcher(l), bm = Pattern.compile("^#BPM(\\w\\w):\\s*(.*)$").matcher(l);
            if (bm.matches()) { bpms.put(bm.group(1), bm.group(2)); continue; }
            if (m.matches()) {
                int bar = Integer.parseInt(m.group(1)) + base;
                last = Math.max(last, bar);
                if (m.group(2).equals("02")) bars.put(bar, num(m.group(3), 4)); else data.add(new String[]{String.valueOf(bar), m.group(2), m.group(3).replaceAll("\\s", "")});
                continue;
            }
            String[] a = l.substring(1).split("[\\s:]+", 2);
            if (a[0].equalsIgnoreCase("MEASUREBS")) base = (int) num(a[1], 0); else if (a.length > 1) head.put(a[0].toUpperCase(Locale.ROOT), a[1].replaceAll("^\"|\"$", ""));
        }
        double[] start = new double[last + 2];
        double len = 4;
        for (int i = 0; i <= last; i++) { len = bars.getOrDefault(i, len); start[i + 1] = start[i] + len; }
        Tempo t = new Tempo();
        for (String[] a : data) if (a[1].equals("08")) for (int i = 0, k = a[2].length() / 2; i < k; i++) { String v = a[2].substring(i * 2, i * 2 + 2); int bar = Integer.parseInt(a[0]); if (!v.equals("00")) t.bpm(start[bar] + (start[bar + 1] - start[bar]) * i / k, num(bpms.get(v), 0)); }
        Draft d = song(songs, Bundle.dir(n) + head.getOrDefault("WAVE", ""), "SUS chart");
        double off = -num(head.get("WAVEOFFSET"), 0) * 1000;
        if (d.song.timing.isEmpty()) { t.write(d.song, off); d.song.title = or(head.get("TITLE"), b.name); d.song.artist = or(head.get("ARTIST"), ""); String a = b.find(n, head.get("WAVE")); d.stem(a != null ? a : b.music(n), null); }
        Part p = player("launchpad").lanes(6);
        List<double[]> holds = new ArrayList<>(); // beat, lane, kind, key
        for (String[] a : data) {
            char kind = a[1].charAt(0);
            if (kind != '1' && kind != '2' && kind != '3' && kind != '4') continue;
            int bar = Integer.parseInt(a[0]), x = Integer.parseInt(a[1].substring(1, 2), 36), k = a[2].length() / 2;
            for (int i = 0; i < k; i++) {
                char v = a[2].charAt(i * 2);
                if (v == '0') continue;
                double beat = start[bar] + (start[bar + 1] - start[bar]) * i / k;
                int w = Character.digit(a[2].charAt(i * 2 + 1), 36), lane = (int) Math.max(0, Math.min(5, (x + w / 2.0) * 6 / 16));
                if (kind == '1') { if (v <= '3' || v == '5' || v == '6') p.notes.add(new Note(t.ms(beat) + off, lane, 0, -1)); }
                else holds.add(new double[]{beat, lane, v - '0', a[1].length() > 2 ? a[1].charAt(2) + kind * 256 : kind * 256});
            }
        }
        holds.sort(java.util.Comparator.comparingDouble(h -> h[0]));
        Map<Double, double[]> open = new HashMap<>();
        for (double[] h : holds) if (h[2] == 1) open.put(h[3], h); else if (h[2] == 2 && open.containsKey(h[3])) { double[] s = open.remove(h[3]); double from = t.ms(s[0]) + off; int l = (int) s[1]; p.notes.removeIf(q -> Math.abs(q.time() - from) < 1 && q.lane() == l); p.notes.add(new Note(from, l, t.ms(h[0]) + off - from, -1)); }
        String diff = switch (or(head.get("DIFFICULTY"), "").split(":")[0]) { case "0" -> "easy"; case "1" -> "normal"; case "2" -> "hard"; case "3" -> "expert"; case "4" -> "master"; default -> Bundle.stem(Bundle.base(n)); };
        put(d, diff, p, 1.8);
    }

    // ---------------------------------------------------------------- A Dance of Fire and Ice

    private static void adofai(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        if (Bundle.base(n).equalsIgnoreCase("backup.adofai") && b.only == null) return;
        JsonObject o = J.parse(b.text(n).replaceAll(",(\\s*[}\\]])", "$1")), s = J.obj(o, "settings");
        List<Double> angles = new ArrayList<>();
        if (o.has("angleData")) for (JsonElement e : J.arr(o, "angleData")) angles.add(J.num(e, 0));
        else {
            String letters = "RpJEToUqGQHWLxNZFVDYBCMA5678!", path = J.str(o, "pathData", "");
            double[] deg = {0, 15, 30, 45, 60, 75, 90, 105, 120, 135, 150, 165, 180, 195, 210, 225, 240, 255, 270, 285, 300, 315, 330, 345, 555, 666, 777, 888, 999};
            for (char c : path.toCharArray()) { int i = letters.indexOf(c); angles.add(i < 0 ? 0 : deg[i]); }
        }
        Map<Integer, List<JsonObject>> acts = new HashMap<>();
        for (JsonElement e : J.arr(o, "actions")) acts.computeIfAbsent((int) J.num(J.obj(e), "floor", 0), k -> new ArrayList<>()).add(J.obj(e));
        double bpm = Math.max(1, J.num(s, "bpm", 100)), pitch = Math.max(1, J.num(s, "pitch", 100)) / 100, ms = J.num(s, "offset", 0) / 1, dir = 0;
        boolean cw = true;
        Draft d = song(songs, n, "A Dance of Fire and Ice");
        d.song.timing.add(new double[]{ms, bpm});
        SynthTrack taps = new SynthTrack(); // spread over the lanes by the chart maker: the game itself has one button
        for (int i = 0; i < angles.size(); i++) {
            for (JsonObject a : acts.getOrDefault(i, List.of())) switch (J.str(a, "eventType", "")) {
                case "Twirl" -> cw = !cw;
                case "SetSpeed" -> { double was = bpm; bpm = J.str(a, "speedType", "Bpm").equals("Multiplier") ? bpm * J.num(a, "bpmMultiplier", 1) : J.num(a, "beatsPerMinute", bpm); if (bpm <= 0) bpm = was; if (bpm != was) d.song.timing.add(new double[]{ms, bpm}); }
                default -> { }
            }
            double next = angles.get(i);
            if (next == 999) { dir = (dir + 180) % 360; continue; } // a midspin tile takes no time
            double turn = ((cw ? 1 : -1) * (dir + 180 - next) % 360 + 720) % 360;
            if (turn < .001) turn = 360;
            double pause = 0;
            for (JsonObject a : acts.getOrDefault(i, List.of())) if (J.str(a, "eventType", "").equals("Pause")) pause += J.num(a, "duration", 0);
            if (i > 0) taps.notes.add(new double[]{ms, 100, 60 + (next / 15) % 12, .8});
            ms += (i == 0 ? 0 : (turn / 180 + pause) * 60000 / bpm);
            dir = next;
        }
        taps.notes.add(new double[]{ms, 100, 60, .8});
        d.song.title = or(J.str(s, "song", ""), b.name).replaceAll("<[^>]*>", "");
        d.song.artist = J.str(s, "artist", "").replaceAll("<[^>]*>", "");
        String a = b.find(n, J.str(s, "songFilename", ""));
        d.stem(a != null ? a : b.music(n), null);
        Charter.partFrom(d.song, taps, "Player", "launchpad");
        if (pitch != 1) d.notes.add(d.song.title + " is meant to be played at " + Math.round(pitch * 100) + "% speed");
    }

    // ---------------------------------------------------------------- Phigros

    private static boolean phigros(Bundle b, String n) {
        try { String t = b.text(n); return t.contains("judgeLineList") && (t.contains("notesAbove") || t.contains("BPMList")); } catch (java.io.IOException e) { return false; }
    }
    private static double beat(JsonElement e) { if (e == null || !e.isJsonArray()) return J.num(e, 0); JsonArray a = e.getAsJsonArray(); return J.num(a, 0, 0) + J.num(a, 1, 0) / Math.max(1, J.num(a, 2, 1)); }
    private static void phi(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        JsonObject o = J.parse(b.text(n)), meta = J.obj(o, "META");
        Draft d = song(songs, Bundle.dir(n), "Phigros");
        Part p = player("piano");
        boolean first = d.song.timing.isEmpty();
        if (o.has("BPMList")) {
            Tempo t = new Tempo();
            for (JsonElement e : J.arr(o, "BPMList")) t.bpm(beat(J.obj(e).get("startTime")), J.num(J.obj(e), "bpm", 120));
            double off = J.num(meta, "offset", 0);
            if (first) t.write(d.song, off);
            for (JsonElement le : J.arr(o, "judgeLineList")) for (JsonElement e : J.arr(J.obj(le), "notes")) {
                JsonObject x = J.obj(e);
                if (J.num(x, "isFake", 0) != 0) continue;
                double at = t.ms(beat(x.get("startTime"))) + off;
                phiNote(p, at, J.num(x, "positionX", 0) / 675, J.num(x, "type", 1) == 2 ? t.ms(beat(x.get("endTime"))) + off - at : 0, J.num(x, "type", 1) == 4);
            }
        } else {
            double off = J.num(o, "offset", 0) * 1000;
            for (JsonElement le : J.arr(o, "judgeLineList")) {
                JsonObject line = J.obj(le);
                double unit = 1875 / Math.max(1, J.num(line, "bpm", 120));
                if (d.song.timing.isEmpty()) d.song.timing.add(new double[]{off, J.num(line, "bpm", 120)});
                for (String k : new String[]{"notesAbove", "notesBelow"}) for (JsonElement e : J.arr(line, k)) {
                    JsonObject x = J.obj(e);
                    int type = (int) J.num(x, "type", 1);
                    phiNote(p, J.num(x, "time", 0) * unit + off, J.num(x, "positionX", 0) / 9, type == 3 ? J.num(x, "holdTime", 0) * unit : 0, type == 2);
                }
            }
        }
        String title = J.str(meta, "name", b.name), song = J.str(meta, "song", ""), level = J.str(meta, "level", Bundle.stem(Bundle.base(n)));
        for (String f : new String[]{"info.txt", "info.yml", "settings.txt"}) if (b.has(Bundle.dir(n) + f)) for (String l : b.text(Bundle.dir(n) + f).lines().toList()) {
            int i = l.indexOf(':');
            if (i < 0) continue;
            String v = l.substring(i + 1).trim().replaceAll("^['\"]|['\"]$", "");
            switch (l.substring(0, i).trim().toLowerCase(Locale.ROOT)) { case "name" -> title = or(v, title); case "song", "music" -> song = or(v, song); case "level" -> level = or(v, level); case "composer" -> d.song.artist = v; default -> { } }
        }
        d.song.title = title;
        if (d.song.artist.isBlank()) d.song.artist = J.str(meta, "composer", "");
        String a = b.find(n, song);
        d.stem(a != null ? a : b.music(n), null);
        put(d, level, p, 1.6);
    }
    /** Drag notes come in thick swarms: keep the ones a finger could play. */
    private static void phiNote(Part p, double ms, double x, double len, boolean drag) {
        int lane = lane4(Math.floor((Math.max(-1, Math.min(.999, x)) + 1) * 2));
        if (drag) for (int i = p.notes.size() - 1; i >= 0 && i > p.notes.size() - 6; i--) if (Math.abs(p.notes.get(i).time() - ms) < 120) return;
        p.notes.add(new Note(ms, lane, len, -1));
    }

    // ---------------------------------------------------------------- Trombone Champ

    private static void trombone(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        JsonObject o = J.parse(b.text(n));
        Draft d = song(songs, n, "Trombone Champ");
        double bpm = Math.max(1, J.num(o, "tempo", 120)), beat = 60000 / bpm;
        d.song.timing.add(new double[]{0, bpm});
        d.song.title = J.str(o, "name", J.str(o, "shortName", b.name));
        d.song.artist = J.str(o, "author", "");
        SynthTrack t = new SynthTrack();
        for (JsonElement e : J.arr(o, "notes")) if (e.isJsonArray()) { JsonArray a = e.getAsJsonArray(); t.notes.add(new double[]{J.num(a, 0, 0) * beat, J.num(a, 1, 0) * beat, 60 + J.num(a, 2, 0) / 13.75, .8}); }
        for (JsonElement e : J.arr(o, "lyrics")) { JsonObject l = J.obj(e); d.song.lyrics.add(new Object[]{J.num(l, "bar", 0) * beat, J.str(l, "text", "")}); }
        d.stem(b.music(n), null);
        Charter.partFrom(d.song, t, "Trombone", "trombone");
    }

    // ---------------------------------------------------------------- Sound Space

    private static boolean space(Bundle b, String n) { try { byte[] d = b.bytes(n); return d.length < 20 << 20 && new String(d, 0, Math.min(400, d.length), java.nio.charset.StandardCharsets.ISO_8859_1).matches("(?s)^[^,|]{0,120}(,-?[\\d.]+\\|-?[\\d.]+\\|\\d+){3,}.*"); } catch (java.io.IOException e) { return false; } }
    private static void soundSpace(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Draft d = song(songs, n, "Sound Space");
        Part p = player("launchpad");
        int last = -1;
        double lastT = -1e9;
        for (String s : b.text(n).split(",")) {
            String[] a = s.split("\\|");
            if (a.length != 3) continue;
            double x = num(a[0], 1), y = num(a[1], 1), ms = num(a[2], 0);
            int lane = (int) Math.max(0, Math.min(3, Math.round((2 - x) * 1.5)));
            if (lane == last && ms - lastT < 200) lane = (lane + (y > 1 ? 1 : 3)) % 4;
            p.notes.add(new Note(ms, lane, 0, -1));
            last = lane; lastT = ms;
        }
        d.song.title = Fnf.nice(Bundle.stem(Bundle.base(n)));
        d.stem(b.music(n), null);
        put(d, "normal", p, 1.6);
    }
    private Arcade() {}
}
