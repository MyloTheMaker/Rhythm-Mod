package dev.rhythmmod.song.imports;

import com.google.gson.JsonArray;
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

/** Quaver (.qua, .qp), Malody (.mc, .mcz) and Beat Saber (Info.dat). */
final class Others {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        Map<String, Draft> songs = new LinkedHashMap<>();
        for (String n : b.charts()) {
            String e = Bundle.ext(n);
            if (e.equals("qua")) { taken.add(n); Importer.attempt(n, problems, () -> quaver(b, n, songs)); }
            else if (e.equals("mc")) { taken.add(n); Importer.attempt(n, problems, () -> malody(b, n, songs)); }
            else if (Bundle.base(n).equalsIgnoreCase("info.dat")) { taken.add(n); Importer.attempt(n, problems, () -> saber(b, n, songs)); }
        }
        for (Draft d : songs.values()) { Sorting.byCount(d.song); out.add(d); }
    }

    private static void put(Draft d, String diff, Part p, double speed) {
        Chart c = new Chart();
        c.speed = speed;
        c.add(p);
        while (d.song.charts.containsKey(diff)) diff += "'";
        d.song.charts.put(diff, c);
    }

    private static void quaver(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Map<String, String> head = new HashMap<>(), item = null;
        List<Map<String, String>> times = new ArrayList<>(), hits = new ArrayList<>();
        String sec = "";
        for (String l : b.text(n).lines().toList()) {
            if (l.isBlank()) continue;
            boolean top = !Character.isWhitespace(l.charAt(0)) && l.charAt(0) != '-';
            String t = l.trim();
            if (top) { int i = t.indexOf(':'); if (i < 0) continue; sec = t.substring(0, i); head.put(sec, unquote(t.substring(i + 1))); continue; }
            if (t.startsWith("- ")) { item = new HashMap<>(); if (l.indexOf('-') <= 2) { if (sec.equals("TimingPoints")) times.add(item); else if (sec.equals("HitObjects")) hits.add(item); } t = t.substring(2).trim(); }
            int i = t.indexOf(':');
            if (item != null && i > 0) item.putIfAbsent(t.substring(0, i), unquote(t.substring(i + 1)));
        }
        Draft d = songs.computeIfAbsent(Bundle.dir(n) + head.get("AudioFile"), k -> new Draft("Quaver"));
        if (d.song.timing.isEmpty()) {
            d.song.title = head.getOrDefault("Title", b.name);
            d.song.artist = head.getOrDefault("Artist", "");
            double from = Deltarune.num(head.get("SongPreviewTime"), -1);
            if (from > 0) d.song.preview = from;
            for (Map<String, String> t : times) d.song.timing.add(new double[]{Deltarune.num(t.get("StartTime"), 0), Deltarune.num(t.get("Bpm"), 120)});
            d.stem(b.find(n, head.get("AudioFile")), null);
        }
        Part p = new Part("main", "Player", "launchpad").lanes(head.getOrDefault("Mode", "Keys4").contains("7") ? 7 : 4);
        for (Map<String, String> h : hits) {
            double t = Deltarune.num(h.get("StartTime"), 0), end = Deltarune.num(h.get("EndTime"), 0);
            p.notes.add(new Note(t, (int) Deltarune.num(h.get("Lane"), 1) - 1, end > t ? end - t : 0, -1));
        }
        put(d, head.getOrDefault("DifficultyName", "normal"), p, 1.8);
    }
    private static String unquote(String s) { return s.trim().replaceAll("^['\"]|['\"]$", ""); }

    private static double beat(JsonArray a) { return J.num(a, 0, 0) + J.num(a, 1, 0) / Math.max(1, J.num(a, 2, 1)); }
    private static void malody(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        JsonObject o = J.parse(b.text(n)), m = J.obj(o, "meta"), s = J.obj(m, "song");
        if (J.num(m, "mode", 0) != 0) throw new IllegalArgumentException("only Malody's key mode can be imported");
        Tempo t = new Tempo();
        for (JsonElement e : J.arr(o, "time")) t.bpm(beat(J.arr(J.obj(e), "beat")), J.num(J.obj(e), "bpm", 120));
        String sound = "";
        double off = 0;
        Part p = new Part("main", "Player", "launchpad").lanes((int) J.num(J.obj(m, "mode_ext"), "column", 4));
        for (JsonElement e : J.arr(o, "note")) if (J.obj(e).has("sound") && !J.obj(e).has("column")) { sound = J.str(J.obj(e), "sound", ""); off = -J.num(J.obj(e), "offset", 0); }
        for (JsonElement e : J.arr(o, "note")) {
            JsonObject x = J.obj(e);
            if (!x.has("column")) continue;
            double at = t.ms(beat(J.arr(x, "beat")));
            p.notes.add(new Note(at + off, (int) J.num(x, "column", 0), x.has("endbeat") ? t.ms(beat(J.arr(x, "endbeat"))) - at : 0, -1));
        }
        final String file = sound;
        Draft d = songs.computeIfAbsent(Bundle.dir(n) + file, k -> new Draft("Malody"));
        if (d.song.timing.isEmpty()) {
            d.song.title = J.str(s, "title", b.name);
            d.song.artist = J.str(s, "artist", "");
            t.write(d.song, off);
            d.stem(b.find(n, file), null);
        }
        put(d, J.str(m, "version", "normal"), p, 1.8);
    }

    private static void saber(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        JsonObject o = J.parse(b.text(n));
        Draft d = songs.computeIfAbsent(n, k -> new Draft("Beat Saber"));
        double bpm = J.num(o, "_beatsPerMinute", J.num(J.obj(o, "audio"), "bpm", 120)), beat = 60000 / bpm;
        d.song.title = J.str(o, "_songName", J.str(J.obj(o, "song"), "title", b.name));
        d.song.artist = J.str(o, "_songAuthorName", J.str(J.obj(o, "song"), "author", ""));
        d.song.timing.add(new double[]{0, bpm});
        double from = J.num(o, "_previewStartTime", J.num(J.obj(o, "audio"), "previewStartTime", -1));
        if (from > 0) d.song.preview = from * 1000;
        String audio = b.find(n, J.str(o, "_songFilename", J.str(J.obj(o, "audio"), "songFilename", "song.egg")));
        d.stem(audio, null);
        if (audio == null) d.notes.add(d.song.title + " needs its music");
        List<String[]> maps = new ArrayList<>(); // name, file
        for (JsonElement s : J.arr(o, "_difficultyBeatmapSets")) {
            String kind = J.str(J.obj(s), "_beatmapCharacteristicName", "Standard");
            if (kind.startsWith("360") || kind.startsWith("90") || kind.startsWith("Light")) continue;
            for (JsonElement m : J.arr(J.obj(s), "_difficultyBeatmaps")) maps.add(new String[]{J.str(J.obj(m), "_difficulty", "normal") + (kind.equals("Standard") ? "" : " " + kind), J.str(J.obj(m), "_beatmapFilename", "")});
        }
        for (JsonElement m : J.arr(o, "difficultyBeatmaps")) maps.add(new String[]{J.str(J.obj(m), "difficulty", "normal"), J.str(J.obj(m), "beatmapDataFilename", "")});
        for (String[] m : maps) {
            String f = b.find(n, m[1]);
            if (f == null) continue;
            JsonObject c = J.parse(b.text(f));
            Part p = new Part("main", "Player", "launchpad");
            for (JsonElement e : J.arr(c, "_notes")) { JsonObject x = J.obj(e); int ty = (int) J.num(x, "_type", 0); if (ty <= 1 || ty == 3) p.notes.add(new Note(J.num(x, "_time", 0) * beat, Math.max(0, Math.min(3, (int) J.num(x, "_lineIndex", 0))), 0, -1, ty == 3 ? Kind.MINE : Kind.NORMAL)); }
            for (JsonElement e : J.arr(c, "bombNotes")) { JsonObject x = J.obj(e); p.notes.add(new Note(J.num(x, "b", 0) * beat, Math.max(0, Math.min(3, (int) J.num(x, "x", 0))), 0, -1, Kind.MINE)); }
            JsonArray data = J.arr(c, "colorNotesData");
            for (JsonElement e : J.arr(c, "colorNotes")) {
                JsonObject x = J.obj(e), y = data.isEmpty() ? x : J.obj(data.get(Math.max(0, Math.min(data.size() - 1, (int) J.num(x, "i", 0)))));
                p.notes.add(new Note(J.num(x, "b", 0) * beat, Math.max(0, Math.min(3, (int) J.num(y, "x", 0))), 0, -1));
            }
            if (!p.notes.isEmpty()) put(d, m[0].toLowerCase(Locale.ROOT).replace("expertplus", "expert+"), p, 1.6);
        }
    }
    private Others() {}
}
