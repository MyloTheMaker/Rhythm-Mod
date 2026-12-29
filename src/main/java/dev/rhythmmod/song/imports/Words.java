package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Charter;
import dev.rhythmmod.song.Song;
import dev.rhythmmod.song.SynthTrack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Songs with words: UltraStar, Vocaluxe and Performous karaoke (.txt), and .lrc lyrics lying beside a song. */
public final class Words {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        for (String n : b.charts()) {
            if (!Bundle.ext(n).equals("txt") || taken.contains(n)) continue;
            Importer.attempt(n, problems, () -> {
                String t = b.text(n);
                if (!t.contains("#TITLE:") || !t.contains("#BPM:")) return;
                taken.add(n);
                out.add(star(b, n, t));
            });
        }
    }

    private static Draft star(Bundle b, String n, String text) {
        Map<String, String> head = new HashMap<>();
        Draft d = new Draft("UltraStar");
        double bpm = 0, gap = 0, base = 0;
        boolean relative = false;
        SynthTrack[] voices = {new SynthTrack(), new SynthTrack()};
        int who = 0;
        StringBuilder line = new StringBuilder();
        double lineAt = -1, end = 0;
        for (String raw : text.lines().toList()) {
            String l = raw.replaceAll("[\r\uFEFF]", "");
            if (l.startsWith("#")) {
                int i = l.indexOf(':');
                if (i > 0) head.put(l.substring(1, i).trim().toUpperCase(Locale.ROOT), l.substring(i + 1).trim());
                bpm = Deltarune.num(head.getOrDefault("BPM", "").replace(',', '.'), 0) * 4; // four steps to a beat, the way the files count
                gap = Deltarune.num(head.getOrDefault("GAP", "").replace(',', '.'), 0);
                relative = head.getOrDefault("RELATIVE", "").equalsIgnoreCase("yes");
                continue;
            }
            if (bpm <= 0 || l.isEmpty()) continue;
            char c = l.charAt(0);
            double step = 60000 / bpm;
            if (c == 'P') { who = l.replaceAll("\\D", "").equals("2") ? 1 : 0; base = 0; continue; }
            if (c == 'E') break;
            String[] a = l.substring(1).trim().split(" +", 4);
            if (c == '-') {
                if (who == 0 && !line.isEmpty()) { d.song.lyrics.add(new Object[]{lineAt, line.toString().trim()}); line.setLength(0); d.song.lyrics.add(new Object[]{end + 1500, ""}); }
                if (relative && a.length > 1) base += Deltarune.num(a[1], 0);
                continue;
            }
            if (":*FRG".indexOf(c) < 0 || a.length < 3) continue;
            double at = gap + (Deltarune.num(a[0], 0) + base) * step, len = Deltarune.num(a[1], 1) * step;
            voices[who].notes.add(new double[]{at, len, 60 + Deltarune.num(a[2], 0), .8});
            end = at + len;
            if (who == 0) { if (line.isEmpty()) lineAt = at; int k = l.indexOf(a.length > 3 ? a[3] : "\u0000"); String w = a.length > 3 ? a[3] : ""; if (k > 1 && l.charAt(k - 1) == ' ' && l.startsWith("  ", k - 2)) w = " " + w; if (!w.startsWith("~")) line.append(w); }
        }
        if (!line.isEmpty()) d.song.lyrics.add(new Object[]{lineAt, line.toString().trim()});
        // a line that follows straight on doesn't need the gap before it cleared
        d.song.lyrics.sort(java.util.Comparator.comparingDouble(x -> (double) x[0]));
        for (int i = d.song.lyrics.size() - 2; i >= 0; i--) if (((String) d.song.lyrics.get(i)[1]).isEmpty() && (double) d.song.lyrics.get(i + 1)[0] - (double) d.song.lyrics.get(i)[0] < 400) d.song.lyrics.remove(i);
        if (Deltarune.num(head.getOrDefault("PREVIEWSTART", "").replace(',', '.'), 0) > 0) d.song.preview = Deltarune.num(head.get("PREVIEWSTART").replace(',', '.'), 0) * 1000;
        while (bpm > 220) bpm /= 2;
        d.song.timing.add(new double[]{gap, Math.max(20, bpm)});
        d.song.title = head.getOrDefault("TITLE", b.name);
        d.song.artist = head.getOrDefault("ARTIST", "");
        String m = b.find(n, head.getOrDefault("AUDIO", head.get("MP3")));
        d.stem(m != null ? m : b.music(n), null);
        if (d.song.stems.isEmpty()) d.notes.add(d.song.title + " needs its music (" + head.getOrDefault("MP3", "an .mp3") + ") beside it");
        Charter.partFrom(d.song, voices[0], voices[1].notes.isEmpty() ? "Singer" : "Player", "microphone");
        if (!voices[1].notes.isEmpty()) Charter.partFrom(d.song, voices[1], "Opponent", "microphone");
        return d;
    }

    /** Adds the words from a .lrc file. */
    public static void lrc(Song s, String text) {
        Pattern p = Pattern.compile("\\[(\\d+):(\\d+(?:[.:]\\d+)?)]");
        double off = 0;
        for (String l : text.lines().toList()) {
            Matcher o = Pattern.compile("(?i)^\\[offset:\\s*([+-]?\\d+)").matcher(l);
            if (o.find()) { off = Deltarune.num(o.group(1), 0); continue; }
            Matcher m = p.matcher(l);
            List<Double> at = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) { at.add(Integer.parseInt(m.group(1)) * 60000 + Deltarune.num(m.group(2).replace(':', '.'), 0) * 1000 - off); end = m.end(); }
            String w = l.substring(end).replaceAll("<[^>]*>", "").trim();
            for (double t : at) s.lyrics.add(new Object[]{t, w});
        }
        s.lyrics.sort(java.util.Comparator.comparingDouble(x -> (double) x[0]));
    }
    private Words() {}
}
