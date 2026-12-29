package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** osu! maps (.osu, .osz). Mania maps come over as they are; standard, taiko and catch maps are laid out over four lanes. */
final class Osu {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        Map<String, Draft> songs = new LinkedHashMap<>();
        for (String n : b.charts()) {
            if (!Bundle.ext(n).equals("osu")) continue;
            taken.add(n);
            Importer.attempt(n, problems, () -> one(b, n, songs));
        }
        for (Draft d : songs.values()) { Sorting.byCount(d.song); out.add(d); }
    }

    private static void one(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Map<String, String> v = new HashMap<>();
        String sec = "";
        java.util.ArrayList<String[]> hits = new java.util.ArrayList<>(), times = new java.util.ArrayList<>();
        for (String raw : b.text(n).lines().toList()) {
            String l = raw.trim();
            if (l.isEmpty() || l.startsWith("//")) continue;
            if (l.startsWith("[")) { sec = l; continue; }
            if (sec.equals("[HitObjects]")) hits.add(l.split(","));
            else if (sec.equals("[TimingPoints]")) times.add(l.split(","));
            else { int i = l.indexOf(':'); if (i > 0) v.put(l.substring(0, i).trim(), l.substring(i + 1).trim()); }
        }
        String audio = v.getOrDefault("AudioFilename", "");
        Draft d = songs.computeIfAbsent(Bundle.dir(n) + audio, k -> new Draft("osu!"));
        int mode = (int) Deltarune.num(v.get("Mode"), 0), keys = mode == 3 ? (int) Deltarune.num(v.get("CircleSize"), 4) : 4;
        double slider = Deltarune.num(v.get("SliderMultiplier"), 1.4);
        if (d.song.timing.isEmpty()) {
            d.song.title = v.getOrDefault("TitleUnicode", "").isBlank() ? v.getOrDefault("Title", b.name) : v.get("TitleUnicode");
            d.song.artist = v.getOrDefault("ArtistUnicode", "").isBlank() ? v.getOrDefault("Artist", "") : v.get("ArtistUnicode");
            for (String[] t : times) if (t.length > 1 && Deltarune.num(t[1], 0) > 0) d.song.timing.add(new double[]{Deltarune.num(t[0], 0), 60000 / Deltarune.num(t[1], 500)});
            double from = Deltarune.num(v.get("PreviewTime"), -1);
            if (from > 0) d.song.preview = from;
            boolean kiai = false;
            for (String[] t : times) if (t.length > 7) { boolean k = ((int) Deltarune.num(t[7], 0) & 1) != 0; if (k != kiai) { d.song.cues.add(new Cue(Deltarune.num(t[0], 0), "kiai", k ? 1 : 0, 0)); kiai = k; } }
            d.stem(b.find(n, audio), null);
            if (d.song.stems.isEmpty()) d.notes.add(d.song.title + " needs its music (" + audio + ")");
        }
        Part p = new Part("main", "Player", mode == 1 ? "drum_kit" : "launchpad").lanes(keys);
        int last = -1;
        double lastT = -1e9;
        for (String[] h : hits) {
            if (h.length < 4) continue;
            double x = Deltarune.num(h[0], 0), y = Deltarune.num(h[1], 0), t = Deltarune.num(h[2], 0), len = 0;
            int type = (int) Deltarune.num(h[3], 1), sound = h.length > 4 ? (int) Deltarune.num(h[4], 0) : 0, lane;
            if (mode == 3) {
                lane = Math.max(0, Math.min(keys - 1, (int) Math.floor(x * keys / 512)));
                if ((type & 128) != 0 && h.length > 5) len = Deltarune.num(h[5].split(":")[0], t) - t;
            } else {
                if ((type & 8) != 0 && h.length > 5) len = Deltarune.num(h[5].split(":")[0], t) - t;
                else if ((type & 2) != 0 && h.length > 7) {
                    double beat = 500, sv = 1;
                    for (String[] q : times) { if (q.length < 2 || Deltarune.num(q[0], 0) > t + 1) break; double bl = Deltarune.num(q[1], 500); if (bl > 0) { beat = bl; sv = 1; } else sv = Math.max(.1, Math.min(10, -100 / bl)); }
                    len = Deltarune.num(h[7], 0) * Deltarune.num(h[6], 1) / (slider * 100 * sv) * beat;
                }
                if (mode == 1) { boolean rim = (sound & 10) != 0; lane = rim ? (last == 0 ? 3 : 0) : (last == 1 ? 2 : 1); }
                else {
                    lane = (int) Math.max(0, Math.min(3, x / 128));
                    if (lane == last && t - lastT < 260) lane = (lane + (y > 192 ? 1 : 3)) % 4;
                }
                if (len < 220) len = 0;
            }
            p.notes.add(new Note(t, lane, len, -1));
            last = lane;
            lastT = t;
        }
        Chart c = new Chart();
        c.speed = Math.max(1, Math.min(3, Deltarune.num(v.get("ApproachRate"), 5) / 4));
        if (mode == 3) c.speed = 1.8;
        c.add(p);
        String diff = v.getOrDefault("Version", "normal");
        while (d.song.charts.containsKey(diff)) diff += "'";
        d.song.charts.put(diff, c);
    }
    private Osu() {}
}
