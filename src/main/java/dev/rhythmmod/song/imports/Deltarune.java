package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deltarune's rhythm game: the chart editor's own files (music_timing_NAME.txt, _drums, _vocals; "seconds,button,end"), songlist.txt,
 * Enhanced Rhythm Songs (music_timing_customsongN...) and Lightners Live NEO (.neo). Kris plays lead, Susie drums, Ralsei sings.
 */
final class Deltarune {
    private static final Pattern FILE = Pattern.compile("(?i)music_timing_(.+?)(_drums|_vocals)?(_hard)?\\.txt");
    private static final Pattern HEAD = Pattern.compile("^([^:]+):\\s*\"?(.*?)\"?\\s*$");
    private static final String[] WHO = {"kris", "susie", "ralsei"};

    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) throws Exception {
        Map<String, Draft> songs = new LinkedHashMap<>();
        for (String n : b.charts()) {
            Matcher m = FILE.matcher(Bundle.base(n));
            if (!m.find() || m.end() != Bundle.base(n).length()) continue;
            String id = m.group(1);
            Matcher ers = Pattern.compile("(?i)customsong_(?:info|lyrics|events)(.+)").matcher(id);
            if (ers.matches()) id = "customsong" + ers.group(1);
            if (id.toLowerCase(Locale.ROOT).endsWith("_timechanges")) id = id.substring(0, id.length() - 12);
            String key = Bundle.dir(n) + id.toLowerCase(Locale.ROOT), song = id;
            taken.add(n);
            if (!songs.containsKey(key)) Importer.attempt(n, problems, () -> songs.put(key, timing(b, n, song)));
        }
        songs.values().removeIf(d -> d.song.charts.values().stream().allMatch(c -> c.parts.values().stream().allMatch(p -> p.notes.isEmpty())));
        out.addAll(songs.values());
        for (String n : b.charts()) {
            if (!Bundle.ext(n).equals("neo") || taken.contains(n)) continue;
            boolean hard = Bundle.stem(n).toLowerCase(Locale.ROOT).endsWith("_hard");
            if (hard && b.has(n.substring(0, n.length() - 9) + ".neo")) { if (b.only == null) continue; }
            taken.add(n);
            Importer.attempt(n, problems, () -> {
                String plain = hard && b.has(n.substring(0, n.length() - 9) + ".neo") ? n.substring(0, n.length() - 9) + ".neo" : n;
                Draft d = new Draft("Deltarune");
                neo(b, plain, d, plain.equals(n) && hard ? "hard" : "normal");
                String h = Bundle.stem(plain) + "_hard.neo";
                if (b.has(h)) neo(b, h, d, "hard");
                out.add(d);
            });
        }
    }

    private static Part part(int who) { return new Part(WHO[who], new String[]{"Kris (lead)", "Susie (drums)", "Ralsei (vocals)"}[who], new String[]{"electric_guitar", "drum_kit", "microphone"}[who]); }

    /** Two buttons in Deltarune, three for Ralsei. Spread over four lanes so they're played with both hands and don't sit on one key. */
    private static void notes(Part p, List<double[]> rows, int who) {
        double last = -1e9;
        int run = 0, lastType = -1;
        for (double[] r : rows) {
            int type = (int) r[1];
            double t = r[0] * 1000, len = r[2] > r[0] ? (r[2] - r[0]) * 1000 : 0;
            int lane;
            if (who == 2) lane = Math.min(3, Math.max(0, type)) + (type == 1 && run % 2 == 1 ? 1 : 0) + (type >= 2 ? 1 : 0);
            else {
                if (type == lastType && t - last < 700) run++; else run = 0;
                lane = type <= 0 ? run % 2 : type == 1 ? 3 - run % 2 : 2; // 0 = left hand, 1 = right hand
            }
            p.notes.add(new Note(t, Math.min(3, lane), len, -1));
            last = t;
            lastType = type;
        }
    }

    private static List<double[]> rows(Iterable<String> lines) {
        List<double[]> out = new ArrayList<>();
        for (String l : lines) {
            String[] a = l.trim().split("[,|]");
            if (a.length < 2) continue;
            try { out.add(new double[]{Double.parseDouble(a[0].trim()), Double.parseDouble(a[1].trim()), a.length > 2 && !a[2].isBlank() ? Double.parseDouble(a[2].trim()) : 0}); } catch (NumberFormatException ignored) {}
        }
        out.sort(java.util.Comparator.comparingDouble(r -> r[0]));
        return out;
    }

    private static Draft timing(Bundle b, String n, String id) throws Exception {
        Draft d = new Draft("Deltarune");
        String dir = Bundle.dir(n), base = dir + "music_timing_" + id;
        d.song.title = Fnf.nice(id.replace("customsong", "Custom song "));
        for (String hard : new String[]{"", "_hard"}) {
            Chart c = new Chart();
            String[] suffix = {"", "_drums", "_vocals"};
            for (int i = 0; i < 3; i++) {
                String f = base + suffix[i] + hard + ".txt";
                if (!b.has(f)) continue;
                notes(c.add(part(i)), rows(b.text(f).lines().toList()), i);
            }
            if (!c.parts.isEmpty()) d.song.charts.put(hard.isEmpty() ? "normal" : "hard", c);
        }
        String mix = null, lead = null;
        double bpm = 120, speed = 120;
        if (id.toLowerCase(Locale.ROOT).startsWith("customsong")) {
            String slot = id.substring(10), info = dir + "music_timing_customsong_info" + slot + ".txt", lyr = dir + "music_timing_customsong_lyrics" + slot + ".txt";
            if (b.has(info)) {
                List<String> v = b.text(info).lines().map(String::trim).toList();
                mix = at(v, 0); lead = at(v, 1); bpm = num(at(v, 3), 120); speed = num(at(v, 4), 120);
                if (!at(v, 9).isEmpty()) d.song.title = at(v, 9);
                if (!at(v, 10).equalsIgnoreCase("true")) mix = lead.isEmpty() ? mix : lead; // then the second file has everything in it
            }
            if (b.has(lyr)) for (String l : b.text(lyr).lines().toList()) lyric(d, l.split(",", 3));
        } else {
            String list = b.find(n, "songlist.txt");
            if (list != null) for (String l : b.text(list).lines().toList()) {
                String[] a = l.trim().split(";");
                if (a.length < 8 || !a[1].equalsIgnoreCase(id)) continue;
                d.song.title = a[0]; bpm = num(a[2], 120); speed = num(a[4], 120); mix = a[7];
            }
        }
        d.song.timing.add(new double[]{0, bpm});
        String changes = base + "_timechanges.txt";
        if (b.has(changes)) for (double[] r : rows(b.text(changes).lines().map(x -> x.replaceAll("^([^,]*,[^,]*).*", "$1")).toList())) d.song.timing.add(new double[]{r[0] * 1000, r[1]});
        for (Chart c : d.song.charts.values()) c.speed = Math.max(.7, Math.min(3, speed / 100));
        audio(b, n, d, mix, lead, id);
        return d;
    }

    private static void neo(Bundle b, String n, Draft d, String diff) throws Exception {
        List<String> lines = b.text(n).lines().toList();
        Map<String, String> head = new LinkedHashMap<>();
        int i = 0;
        for (; i < lines.size() && !lines.get(i).isBlank(); i++) { Matcher m = HEAD.matcher(lines.get(i)); if (m.matches()) head.put(m.group(1).trim().toLowerCase(Locale.ROOT), m.group(2)); }
        i++;
        if (i < lines.size() && lines.get(i).trim().startsWith("(/!")) i++;
        List<List<String>> secs = new ArrayList<>(List.of(new ArrayList<>()));
        for (; i < lines.size(); i++) if (lines.get(i).isBlank()) secs.add(new ArrayList<>()); else secs.get(secs.size() - 1).add(lines.get(i));
        Chart c = new Chart();
        c.speed = Math.max(.7, Math.min(3, num(head.get("note speed"), 120) / 100));
        for (int k = 0; k < 3 && k < secs.size(); k++) { List<double[]> r = rows(secs.get(k)); if (!r.isEmpty()) notes(c.add(part(k)), r, k); }
        d.song.charts.put(diff, c);
        if (!d.song.timing.isEmpty()) return;
        d.song.title = Bundle.stem(Bundle.base(n)).replaceFirst("(?i)_hard$", "");
        d.song.artist = head.getOrDefault("author", "");
        d.song.timing.add(new double[]{0, num(head.get("bpm"), 120)});
        Pattern note = Pattern.compile("-?[\\d.]+[|,]\\d[|,][\\d.]+([|,]\\d)?");
        for (int k = 3; k < secs.size(); k++) {
            List<String> s = secs.get(k);
            if (s.isEmpty() || !s.stream().allMatch(l -> l.contains("|") && num(l.split("\\|")[0], Double.NaN) == num(l.split("\\|")[0], Double.NaN) && !note.matcher(l.trim()).matches())) continue;
            for (String l : s) lyric(d, l.split("\\|", 3));
            break;
        }
        String all = head.get("music file"), without = head.get("music file no guitar");
        boolean layered = num(head.get("layer music files"), 0) != 0;
        audio(b, n, d, layered && without != null && !without.isBlank() ? without : all, layered ? all : null, d.song.title);
    }

    private static void lyric(Draft d, String[] a) {
        double t = num(a[0], Double.NaN);
        if (!Double.isNaN(t)) d.song.lyrics.add(new Object[]{t * 1000, a.length > 1 ? a[1].replaceAll(",+$", "").trim() : ""});
    }

    private static void audio(Bundle b, String n, Draft d, String mix, String lead, String id) {
        String m = b.find(n, mix), l = lead == null || lead.equals(mix) ? null : b.find(n, lead);
        if (m == null) for (String f : b.names()) if (Bundle.audio(f) && Bundle.plain(Bundle.stem(Bundle.base(f))).contains(Bundle.plain(id))) { m = f; break; }
        if (m == null) { List<String> near = b.audioIn(Bundle.dir(n)); if (near.size() == 1) m = near.get(0); }
        if (m == null) { d.notes.add(d.song.title + " needs its music" + (mix == null || mix.isBlank() ? "" : " (" + Bundle.base(mix.replace('\\', '/')) + ")") + ": put the .ogg beside the chart and import again"); return; }
        d.stem(m, null);
        // only when both files are meant to sound together
        if (l != null) d.stem(l, WHO[0]);
    }

    private static String at(List<String> v, int i) { return i < v.size() ? v.get(i) : ""; }
    static double num(String s, double d) { try { return Double.parseDouble(s.trim()); } catch (RuntimeException e) { return d; } }
    private Deltarune() {}
}
