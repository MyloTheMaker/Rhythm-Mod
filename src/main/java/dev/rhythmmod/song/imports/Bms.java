package dev.rhythmmod.song.imports;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.rhythmmod.song.Chart;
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

/** BMS and its family (.bms .bme .bml .pms), BMSON, and DTXMania's drum charts (.dtx, .gda). Their music is hundreds of short sounds, one per note. */
final class Bms {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        Map<String, Draft> songs = new LinkedHashMap<>();
        for (String n : b.charts()) {
            String e = Bundle.ext(n);
            if (List.of("bms", "bme", "bml", "pms", "dtx", "gda").contains(e)) { taken.add(n); Importer.attempt(n, problems, () -> one(b, n, e, songs)); }
            else if (e.equals("bmson")) { taken.add(n); Importer.attempt(n, problems, () -> bmson(b, n, songs)); }
        }
        for (Draft d : songs.values()) { Sorting.byCount(d.song); out.add(d); }
    }

    private record Obj(double beat, String channel, String value) {}

    private static void one(Bundle b, String n, String type, Map<String, Draft> songs) throws Exception {
        boolean dtx = type.equals("dtx") || type.equals("gda");
        Map<String, String> head = new HashMap<>(), wav = new HashMap<>(), bpms = new HashMap<>(), stops = new HashMap<>();
        Map<Integer, Double> bars = new HashMap<>();
        List<String[]> lines = new ArrayList<>();
        int last = 0, skip = 0;
        for (String raw : b.text(n).lines().toList()) {
            String l = raw.trim();
            if (!l.startsWith("#")) continue;
            String up = l.toUpperCase(Locale.ROOT);
            // songs that change by chance: take the first way
            if (up.startsWith("#IF")) { skip = up.replaceAll("\\D", "").equals("1") ? 0 : 1; continue; }
            if (up.startsWith("#ENDIF") || up.startsWith("#END IF")) { skip = 0; continue; }
            if (skip > 0) continue;
            if (l.length() > 6 && l.substring(1, 4).chars().allMatch(Character::isDigit) && l.indexOf(':') == 6) {
                int bar = Integer.parseInt(l.substring(1, 4));
                String ch = up.substring(4, 6), v = l.substring(7).trim().replaceAll("[;_\\s].*$|_", "").trim();
                last = Math.max(last, bar);
                if (ch.equals("02")) bars.put(bar, Math.max(1e-3, Deltarune.num(v, 1))); else lines.add(new String[]{String.valueOf(bar), ch, v});
                continue;
            }
            String[] a = l.substring(1).split(dtx ? "[:\\s]+" : "\\s+", 2);
            String k = a[0].toUpperCase(Locale.ROOT), v = a.length > 1 ? a[1].replaceAll("^:\\s*|\\s*;.*$", "").trim() : "";
            if (k.length() == 5 && k.startsWith("WAV")) wav.put(k.substring(3), v);
            else if (k.length() == 5 && k.startsWith("BPM")) bpms.put(k.substring(3), v);
            else if (k.length() == 6 && k.startsWith("STOP")) stops.put(k.substring(4), v);
            else head.putIfAbsent(k, v);
        }
        double[] start = new double[last + 2];
        for (int i = 0, keep = 0; i <= last; i++) { if (dtx && bars.containsKey(i)) keep = i; start[i + 1] = start[i] + 4 * (dtx ? bars.getOrDefault(keep, 1.0) : bars.getOrDefault(i, 1.0)); }
        Tempo t = new Tempo();
        t.bpm(0, Deltarune.num(head.get("BPM"), 130));
        List<Obj> objs = new ArrayList<>();
        for (String[] a : lines) {
            int bar = Integer.parseInt(a[0]), k = a[2].length() / 2;
            for (int i = 0; i < k; i++) {
                String v = a[2].substring(i * 2, i * 2 + 2).toUpperCase(Locale.ROOT);
                if (v.equals("00")) continue;
                double beat = start[bar] + (start[bar + 1] - start[bar]) * i / k;
                switch (a[1]) {
                    case "03" -> { try { t.bpm(beat, Integer.parseInt(v, 16) + (dtx ? Deltarune.num(head.get("BASEBPM"), 0) : 0)); } catch (NumberFormatException ignored) {} }
                    case "08" -> t.bpm(beat, Deltarune.num(bpms.get(v), 0));
                    case "09" -> { double s = Deltarune.num(stops.get(v), 0); if (s > 0) t.stop(beat, s / 48 * 60000 / t.bpmAt(beat)); }
                    default -> objs.add(new Obj(beat, a[1], v));
                }
            }
        }
        objs.sort(java.util.Comparator.comparingDouble(Obj::beat));
        String title = head.getOrDefault("TITLE", b.name).replaceAll("\\s*[\\[(<\\-～~【](?:\\d+K(?:EYS?)?|SP|DP|BEGINNER|LIGHT|EASY|NORMAL|HARD|HYPER|ANOTHER|INSANE|EX|MASTER)[^\\])>]*[\\])>\\-～~】]?\\s*$", "").replaceAll("(?i)\\s*\\[[^]]*]\\s*$", "").trim();
        if (title.isEmpty()) title = head.getOrDefault("TITLE", b.name);
        Draft d = songs.computeIfAbsent(Bundle.dir(n), k -> new Draft(dtx ? "DTXMania" : "BMS"));
        boolean first = d.song.timing.isEmpty();
        if (first) { d.song.title = title; d.song.artist = head.getOrDefault("ARTIST", ""); t.write(d.song, 0); }
        Part p = new Part("main", "Player", dtx ? "drum_kit" : "launchpad");
        List<String> keys = dtx ? List.of() : keys(objs, type.equals("pms"));
        String lnobj = head.getOrDefault("LNOBJ", "").toUpperCase(Locale.ROOT);
        Map<Integer, Double> held = new HashMap<>();
        Map<Integer, Integer> lastNote = new HashMap<>();
        Map<String, String> found = new HashMap<>();
        for (Obj o : objs) {
            double ms = t.ms(o.beat);
            char side = o.channel.charAt(0);
            int lane = dtx ? drum(o.channel) : keys.indexOf(plain(o.channel));
            boolean bgm = o.channel.equals("01") || dtx && (o.channel.compareTo("61") >= 0 && o.channel.compareTo("92") <= 0), key = !dtx && "12".indexOf(side) >= 0 || dtx && lane >= 0, ln = !dtx && "56".indexOf(side) >= 0;
            if (!dtx && (side == 'D' || side == 'E')) { int l = keys.indexOf((side == 'D' ? "1" : "2") + o.channel.charAt(1)); if (l >= 0) p.notes.add(new Note(ms, l, 0, -1, Kind.MINE)); continue; }
            if (key && lane >= 0) {
                if (!lnobj.isEmpty() && o.value.equals(lnobj) && lastNote.containsKey(lane)) { int at = lastNote.get(lane); Note x = p.notes.get(at); p.notes.set(at, new Note(x.time(), x.lane(), ms - x.time(), -1)); continue; }
                lastNote.put(lane, p.notes.size());
                p.notes.add(new Note(ms, lane, 0, -1));
            } else if (ln && lane >= 0) {
                Double from = held.remove(lane);
                if (from == null) held.put(lane, ms); else { p.notes.add(new Note(from, lane, ms - from, -1)); continue; }
            }
            if (first && (bgm || key || ln) && wav.containsKey(o.value)) {
                String f = found.computeIfAbsent(o.value, v -> { String x = b.find(n, wav.get(v)); return x == null ? "" : x; });
                if (!f.isEmpty()) d.clips.add(new Draft.Clip(ms, f, 0));
            }
        }
        p.lanes(dtx ? 6 : Math.max(4, keys.size()));
        if (first && d.clips.isEmpty()) d.stem(b.music(n), null);
        if (d.clips.isEmpty() && d.song.stems.isEmpty()) d.notes.add(d.song.title + " needs its sounds beside the chart");
        Chart c = new Chart();
        c.speed = 1.8;
        c.add(p);
        String diff = !head.getOrDefault("DLEVEL", "").isEmpty() ? "level " + head.get("DLEVEL") : switch ((int) Deltarune.num(head.get("DIFFICULTY"), 0)) { case 1 -> "beginner"; case 2 -> "normal"; case 3 -> "hyper"; case 4 -> "another"; case 5 -> "insane"; default -> Fnf.nice(Bundle.stem(Bundle.base(n))); };
        if (!dtx && head.containsKey("PLAYLEVEL")) diff += " " + head.get("PLAYLEVEL");
        while (d.song.charts.containsKey(diff)) diff += "'";
        d.song.charts.put(diff, c);
    }

    /** The key a channel belongs to, whatever kind of note it holds: 11 and 51 are both key 1 of player 1. */
    private static String plain(String ch) { char s = ch.charAt(0); return (s == '5' || s == '1' ? "1" : "2") + ch.charAt(1); }
    /** The keys this chart uses, left to right. The turntable is the outer lane. */
    private static List<String> keys(List<Obj> l, boolean pms) {
        Set<String> used = new java.util.HashSet<>();
        for (Obj o : l) if ("1256".indexOf(o.channel.charAt(0)) >= 0) used.add(plain(o.channel));
        List<String> order = new ArrayList<>(List.of((pms ? "11 12 13 14 15 22 23 24 25" : "16 11 12 13 14 15 18 19 21 22 23 24 25 28 29 26").split(" ")));
        order.retainAll(used);
        return order;
    }
    private static int drum(String ch) {
        return switch (ch) { case "13", "1C", "1B" -> 0; case "12" -> 1; case "11", "18" -> 2; case "14", "15" -> 3; case "17" -> 4; case "16", "19", "1A" -> 5; default -> -1; };
    }

    private static void bmson(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        JsonObject o = J.parse(b.text(n)), info = J.obj(o, "info");
        double res = Math.max(1, J.num(info, "resolution", 240));
        Tempo t = new Tempo();
        t.bpm(0, J.num(info, "init_bpm", J.num(info, "initBPM", 130)));
        for (JsonElement e : J.arr(o, "bpm_events")) t.bpm(J.num(J.obj(e), "y", 0) / res, J.num(J.obj(e), "bpm", 0));
        for (JsonElement e : J.arr(o, "stop_events")) { double at = J.num(J.obj(e), "y", 0) / res; t.stop(at, J.num(J.obj(e), "duration", 0) / res * 60000 / t.bpmAt(at)); }
        Draft d = songs.computeIfAbsent(Bundle.dir(n) + "bmson", k -> new Draft("BMS"));
        boolean first = d.song.timing.isEmpty();
        if (first) { d.song.title = J.str(info, "title", b.name); d.song.artist = J.str(info, "artist", ""); t.write(d.song, 0); }
        Part p = new Part("main", "Player", "launchpad");
        int max = 4;
        for (JsonElement ce : J.arr(o, "sound_channels")) {
            JsonObject c = J.obj(ce);
            String f = b.find(n, J.str(c, "name", ""));
            List<double[]> cuts = new ArrayList<>(); // where the sound starts over
            for (JsonElement e : J.arr(c, "notes")) {
                JsonObject x = J.obj(e);
                double beat = J.num(x, "y", 0) / res, ms = t.ms(beat), len = J.num(x, "l", 0) / res;
                int lane = (int) J.num(x, "x", 0);
                if (lane > 0) { int l = lane == 8 ? 0 : lane; max = Math.max(max, l + 1); p.notes.add(new Note(ms, l, len > 0 ? t.ms(beat + len) - ms : 0, -1)); }
                if (!J.yes(x, "c")) cuts.add(new double[]{ms});
            }
            cuts.sort(java.util.Comparator.comparingDouble(a -> a[0]));
            if (first && f != null) for (int i = 0; i < cuts.size(); i++) if (i == 0 || cuts.get(i)[0] > cuts.get(i - 1)[0]) d.clips.add(new Draft.Clip(cuts.get(i)[0], f, i + 1 < cuts.size() ? cuts.get(i + 1)[0] - cuts.get(i)[0] : 0));
        }
        if (p.notes.stream().noneMatch(x -> x.lane() == 0)) { p.notes.replaceAll(x -> new Note(x.time(), x.lane() - 1, x.length(), -1)); max--; }
        p.lanes(max);
        Chart c = new Chart();
        c.speed = 1.8;
        c.add(p);
        String diff = J.str(info, "chart_name", "normal");
        while (d.song.charts.containsKey(diff)) diff += "'";
        d.song.charts.put(diff, c);
    }
    private Bms() {}
}
