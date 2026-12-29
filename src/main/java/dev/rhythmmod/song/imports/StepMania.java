package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Tempo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** StepMania, Etterna and Project OutFox (.sm, .ssc). */
final class StepMania {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        for (String n : b.charts()) {
            String e = Bundle.ext(n);
            if (!e.equals("ssc") && !e.equals("sma") && !(e.equals("sm") && !(b.only == null && b.has(Bundle.stem(n) + ".ssc")))) continue;
            taken.add(n);
            Importer.attempt(n, problems, () -> {
                Draft d = one(b, n);
                Sorting.byCount(d.song);
                out.add(d);
            });
        }
    }

    private static Draft one(Bundle b, String n) throws Exception {
        Draft d = new Draft("StepMania");
        String text = b.text(n).replaceAll("//[^\n]*", "");
        Map<String, String> head = new HashMap<>(), chart = null;
        List<Map<String, String>> charts = new ArrayList<>();
        for (int i = text.indexOf('#'); i >= 0; ) {
            int c = text.indexOf(':', i), e = text.indexOf(';', i);
            if (c < 0) break;
            if (e < 0) e = text.length();
            if (c < e) {
                String k = text.substring(i + 1, c).trim().toUpperCase(Locale.ROOT), v = text.substring(c + 1, e).trim();
                if (k.equals("NOTEDATA")) charts.add(chart = new HashMap<>());
                else if (chart != null) chart.put(k, v);
                else if (k.equals("NOTES")) {
                    String[] f = v.split(":", 6);
                    if (f.length == 6) charts.add(new HashMap<>(Map.of("STEPSTYPE", f[0].trim(), "DESCRIPTION", f[1].trim(), "DIFFICULTY", f[2].trim(), "NOTES", f[5].trim())));
                } else head.put(k, v);
            }
            i = text.indexOf('#', e);
        }
        d.song.title = head.getOrDefault("TITLETRANSLIT", "").isBlank() ? head.getOrDefault("TITLE", b.name) : head.get("TITLETRANSLIT");
        d.song.artist = head.getOrDefault("ARTIST", "");
        String music = b.find(n, head.get("MUSIC"));
        if (music == null) { List<String> near = b.audioIn(Bundle.dir(n)); if (!near.isEmpty()) music = near.get(0); }
        d.stem(music, null);
        if (music == null) d.notes.add(d.song.title + " needs its music");
        boolean first = true;
        for (Map<String, String> c : charts) {
            String type = c.getOrDefault("STEPSTYPE", "dance-single").toLowerCase(Locale.ROOT);
            if (type.startsWith("lights")) continue;
            Tempo t = tempo(c.containsKey("BPMS") ? c : head);
            double off = -Deltarune.num(c.getOrDefault("OFFSET", head.getOrDefault("OFFSET", "0")), 0) * 1000;
            if (first) {
                t.write(d.song, off);
                first = false;
                double from = Deltarune.num(head.get("SAMPLESTART"), -1);
                if (from > 0) d.song.preview = from * 1000;
                for (String s : c.getOrDefault("SPEEDS", head.getOrDefault("SPEEDS", "")).split(",")) { String[] a = s.trim().split("="); if (a.length >= 2 && d.song.cues.size() < 400) { double len = a.length > 2 ? Deltarune.num(a[2], 0) : 0, at = Deltarune.num(a[0], 0); if (a.length > 3 && a[3].trim().equals("1")) len *= 1000; else len = t.ms(at + len) - t.ms(at); d.song.cues.add(new Cue(t.ms(at) + off, "speed", Math.max(.1, Math.min(6, Deltarune.num(a[1], 1))), Math.min(30, len / 1000))); } }
                for (String s : head.getOrDefault("LABELS", c.getOrDefault("LABELS", "")).split(",")) { String[] a = s.trim().split("=", 2); if (a.length == 2 && !a[1].isBlank() && !a[1].equalsIgnoreCase("Song Start")) d.song.cues.add(new Cue(t.ms(Deltarune.num(a[0], 0)) + off, "section", "", a[1].trim(), 0, 0)); }
            }
            String[] measures = c.getOrDefault("NOTES", c.getOrDefault("NOTES2", "")).split(",");
            Part p = null;
            double[] held = new double[32];
            java.util.Arrays.fill(held, -1);
            for (int m = 0; m < measures.length; m++) {
                List<String> rows = measures[m].lines().map(String::trim).filter(x -> !x.isEmpty()).toList();
                for (int r = 0; r < rows.size(); r++) {
                    String row = rows.get(r).replaceAll("\\{[^}]*}|\\[[^]]*]|<[^>]*>", "");
                    if (p == null) p = new Part("main", "Player", "launchpad").lanes(Math.min(32, row.length()));
                    double at = -1;
                    for (int l = 0; l < row.length() && l < 32; l++) {
                        char ch = row.charAt(l);
                        if (ch == '0') continue;
                        if (at == -1) at = t.ms(m * 4 + r * 4.0 / rows.size()) + off;
                        if (ch == '1' || ch == 'L') p.notes.add(new Note(at, l, 0, -1));
                        else if (ch == 'M') p.notes.add(new Note(at, l, 0, -1, Kind.MINE));
                        else if (ch == '2' || ch == '4') held[l] = at;
                        else if (ch == '3' && held[l] != -1) { p.notes.add(new Note(held[l], l, at - held[l], -1)); held[l] = -1; }
                    }
                }
            }
            if (p == null) continue;
            if (d.song.cues.stream().allMatch(q -> !q.type().equals("speed") || q.a() == 1)) d.song.cues.removeIf(q -> q.type().equals("speed"));
            Chart ch = new Chart();
            ch.speed = 1.6;
            ch.add(p);
            String diff = c.getOrDefault("DIFFICULTY", "").isBlank() ? c.getOrDefault("DESCRIPTION", "normal") : c.get("DIFFICULTY").toLowerCase(Locale.ROOT);
            if (diff.equals("edit") && !c.getOrDefault("DESCRIPTION", "").isBlank()) diff = c.get("DESCRIPTION");
            if (!type.endsWith("single")) diff += " (" + type.substring(type.indexOf('-') + 1) + ")";
            while (d.song.charts.containsKey(diff)) diff += "'";
            d.song.charts.put(diff, ch);
        }
        return d;
    }

    private static Tempo tempo(Map<String, String> m) {
        Tempo t = new Tempo();
        for (String p : m.getOrDefault("BPMS", "0=120").split(",")) { String[] a = p.split("="); if (a.length == 2) t.bpm(Deltarune.num(a[0], 0), Deltarune.num(a[1], 120)); }
        for (String k : new String[]{"STOPS", "DELAYS"}) for (String p : m.getOrDefault(k, "").split(",")) { String[] a = p.split("="); if (a.length == 2) t.stop(Deltarune.num(a[0], 0), Deltarune.num(a[1], 0) * 1000); }
        return t;
    }
    private StepMania() {}
}
