package dev.rhythmmod.song.imports;

import static dev.rhythmmod.song.imports.Arcade.lane4;
import static dev.rhythmmod.song.imports.Arcade.num;
import static dev.rhythmmod.song.imports.Arcade.or;
import static dev.rhythmmod.song.imports.Arcade.player;
import static dev.rhythmmod.song.imports.Arcade.put;
import static dev.rhythmmod.song.imports.Arcade.song;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Tempo;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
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

/**
 * More rhythm games: maimai (simai maidata.txt, .ma2), Chunithm (.c2s), Cytoid, K-Shoot Mania v2 (.kson), Synth Riders, Audica, Rhythia (.sspm),
 * Deemo, Dynamix, BanG Dream (Bestdori), Project Sekai (.usc), O2Jam (.ojn) and Rocksmith (.xml).
 */
final class Games {
    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        Map<String, Draft> songs = new LinkedHashMap<>();
        for (String n : b.charts()) {
            if (taken.contains(n)) continue;
            String base = Bundle.base(n).toLowerCase(Locale.ROOT);
            Importer.One r = switch (Bundle.ext(n)) {
                case "txt" -> Scores.has(b, n, "&inote_") || base.equals("maidata.txt") ? () -> simai(b, n, songs) : null;
                case "ma2", "c2s" -> () -> sega(b, n, songs);
                case "kson" -> () -> kson(b, n, songs);
                case "sspm" -> () -> rhythia(b, n, songs);
                case "ojn" -> () -> o2jam(b, n, songs);
                case "usc" -> () -> beats(b, n, songs);
                case "cues" -> () -> audica(b, n, songs);
                case "bin" -> base.equals("beatmap.meta.bin") ? () -> synthRiders(b, n, songs) : null;
                case "xml" -> Scores.has(b, n, "<CMap") ? () -> dynamix(b, n, songs) : Scores.has(b, n, "<song") && Scores.has(b, n, "<arrangement") ? () -> rocksmith(b, n, songs) : null;
                case "json" -> any(b, n, "\"page_list\"") && any(b, n, "\"note_list\"") ? () -> cytus(b, n, songs)
                    : any(b, n, "\"$id\"") && any(b, n, "\"_time\"") && any(b, n, "\"links\"") ? () -> deemo(b, n, songs)
                    : any(b, n, "\"beat\"") && any(b, n, "\"lane\"") && any(b, n, "\"type\"") ? () -> beats(b, n, songs) : null;
                default -> null;
            };
            if (r == null) continue;
            taken.add(n);
            Importer.attempt(n, problems, r);
        }
        for (Draft d : songs.values()) {
            Sorting.byCount(d.song);
            if (d.song.stems.isEmpty() && d.clips.isEmpty()) d.notes.add(d.song.title + " needs its music beside the chart");
            out.add(d);
        }
    }
    private static boolean any(Bundle b, String n, String s) { try { byte[] d = b.bytes(n); return d.length < 40 << 20 && new String(d, StandardCharsets.ISO_8859_1).contains(s); } catch (java.io.IOException e) { return false; } }
    private static void music(Bundle b, String n, Draft d, String wanted) { String m = b.find(n, wanted); d.stem(m != null ? m : b.music(n), null); }

    // ---------------------------------------------------------------- maimai

    /** The eight buttons sit in a ring: top, right, bottom and left are the four arrows. */
    private static int ring(int button) { return new int[]{2, 3, 3, 1, 1, 0, 0, 2}[Math.floorMod(button - 1, 8)]; }

    private static void simai(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Draft d = song(songs, n, "maimai (simai)");
        Map<String, String> head = new LinkedHashMap<>();
        Matcher f = Pattern.compile("(?ms)^&([A-Za-z_0-9]+)=(.*?)(?=^&[A-Za-z_0-9]+=|\\z)").matcher(b.text(n).replace("\r", ""));
        while (f.find()) head.put(f.group(1).toLowerCase(Locale.ROOT), f.group(2).trim());
        d.song.title = or(head.get("title"), b.name);
        d.song.artist = or(head.get("artist"), "");
        String[] names = {"", "easy", "basic", "advanced", "expert", "master", "re:master", "utage"};
        for (Map.Entry<String, String> e : head.entrySet()) {
            if (!e.getKey().startsWith("inote_") || e.getValue().isBlank()) continue;
            int k = (int) num(e.getKey().substring(6), 0);
            Part p = player("launchpad");
            boolean first = d.song.timing.isEmpty();
            double ms = num(head.get("first_" + k), num(head.get("first"), 0)) * 1000, bpm = num(head.get("wholebpm"), 120), step = 240000 / bpm / 4, div = 4, fixed = 0;
            for (String raw : e.getValue().replaceAll("\\|\\|[^\\n]*", "").replaceAll("\\s", "").split(",", -1)) {
                String t = raw;
                for (Matcher m; (m = Pattern.compile("^[^({\\[]*?(\\(([\\d.]+)\\)|\\{(#?[\\d.]+)})").matcher(t)).find(); t = t.replaceFirst(Pattern.quote(m.group(1)), "")) {
                    if (m.group(2) != null) { bpm = Math.max(1, num(m.group(2), bpm)); if (first) d.song.timing.add(new double[]{ms, bpm}); }
                    else if (m.group(3).startsWith("#")) fixed = num(m.group(3).substring(1), 0) * 1000;
                    else { div = Math.max(1, num(m.group(3), div)); fixed = 0; }
                }
                step = fixed > 0 ? fixed : 240000 / bpm / div;
                if (t.startsWith("E") && t.length() == 1) break;
                for (String one : t.matches("[1-8]{2,}") ? t.split("") : t.split("[/`]")) {
                    Matcher m = Pattern.compile("^([1-8]|[A-E][1-8]?)([^\\[]*)(?:\\[([^\\]]*)])?").matcher(one);
                    if (!m.find()) continue;
                    String at = m.group(1);
                    int button = at.matches("\\d") ? Integer.parseInt(at) : at.length() > 1 ? at.charAt(1) - '0' : 1;
                    double len = m.group(2).contains("h") && m.group(3) != null ? length(m.group(3), bpm) : 0;
                    p.notes.add(new Note(ms, ring(button), len, -1, m.group(2).contains("b") ? Kind.GOLD : Kind.NORMAL));
                }
                ms += step;
            }
            put(d, k > 0 && k < names.length ? names[k] : "level " + k, p, 1.7);
        }
        music(b, n, d, "track.mp3");
    }
    /** [4:1] = one quarter note, [#1.5] = seconds, [150#4:1] = at another speed */
    private static double length(String s, double bpm) {
        int h = s.lastIndexOf('#');
        String t = s.substring(h + 1);
        if (h > 0 && num(s.substring(0, h).replace("#", ""), 0) > 0) bpm = num(s.substring(0, h).replace("#", ""), bpm);
        String[] a = t.split(":");
        return a.length == 2 && num(a[0], 0) > 0 ? 240000 / bpm / num(a[0], 4) * num(a[1], 1) : num(t, 0) * 1000;
    }

    /** The arcade's own text files: name, bar, tick, where. */
    private static void sega(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        boolean mai = Bundle.ext(n).equals("ma2");
        double res = 384;
        Tempo t = new Tempo();
        List<String[]> rows = new ArrayList<>();
        for (String l : b.text(n).lines().toList()) {
            String[] a = l.trim().split("\t+");
            if (a[0].equals("RESOLUTION") && a.length > 1) res = Math.max(1, num(a[1], 384));
            else if (a.length >= 4 && a[1].matches("\\d+") && a[2].matches("\\d+")) rows.add(a);
        }
        for (String[] a : rows) if (a[0].equals("BPM")) t.bpm((num(a[1], 0) + num(a[2], 0) / res) * 4, num(a[3], 120));
        Draft d = song(songs, Bundle.dir(n), mai ? "maimai" : "Chunithm");
        if (d.song.timing.isEmpty()) { t.write(d.song, 0); d.song.title = Bundle.dir(n).isEmpty() ? Fnf.nice(Bundle.stem(Bundle.base(n))) : Fnf.nice(Bundle.base(Bundle.dir(n).replaceAll("/$", ""))); d.stem(b.music(n), null); }
        Part p = player("launchpad");
        for (String[] a : rows) {
            String k = a[0];
            double beat = (num(a[1], 0) + num(a[2], 0) / res) * 4, at = t.ms(beat);
            if (mai) {
                if (!k.matches("(NM|BR|EX|BX|CN)?(TAP|STR|HLD|TTP|THO|BRK|XTP|XHO|BST|XST)")) continue;
                double len = k.endsWith("HLD") || k.endsWith("THO") || k.endsWith("XHO") ? num(a.length > 4 ? a[4] : "", 0) / res * 4 : 0;
                p.notes.add(new Note(at, ring((int) num(a[3], 0) + 1), len > 0 ? t.ms(beat + len) - at : 0, -1));
            } else {
                if (!k.matches("TAP|CHR|FLK|MNE|HLD|HXD|SLD|SLC|SXD|SXC") || k.equals("MNE")) continue;
                double mid = num(a[3], 0) + num(a.length > 4 ? a[4] : "", 4) / 2, len = k.startsWith("H") || k.startsWith("S") ? num(a.length > 5 ? a[5] : "", 0) / res * 4 : 0;
                p.notes.add(new Note(at, lane4(mid / 4), len > 0 ? t.ms(beat + len) - at : 0, -1, k.equals("CHR") ? Kind.GOLD : Kind.NORMAL));
            }
        }
        String s = Bundle.stem(Bundle.base(n));
        String[] names = mai ? new String[]{"basic", "advanced", "expert", "master", "re:master"} : new String[]{"basic", "advanced", "expert", "master", "ultima"};
        int k = s.matches(".*_0\\d") ? s.charAt(s.length() - 1) - '0' : -1;
        put(d, k >= 0 && k < names.length ? names[k] : s, p, 1.7);
    }

    // ---------------------------------------------------------------- Cytus II, Cytoid

    private static void cytus(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        JsonObject o = J.parse(b.text(n)), level = new JsonObject();
        String info = b.find(n, "level.json");
        if (info != null) try { level = J.parse(b.text(info)); } catch (RuntimeException ignored) {}
        Draft d = song(songs, info != null ? info : Bundle.dir(n), "Cytoid");
        double base = Math.max(1, J.num(o, "time_base", 480));
        Tempo t = new Tempo();
        for (JsonElement e : J.arr(o, "tempo_list")) { double v = J.num(J.obj(e), "value", 500000); if (v > 0) t.bpm(J.num(J.obj(e), "tick", 0) / base, 6e7 / v); }
        double off = J.num(o, "music_offset", 0) * 1000;
        String diff = Bundle.stem(Bundle.base(n)), file = J.str(J.obj(level, "music"), "path", null);
        for (JsonElement e : J.arr(level, "charts")) if (Bundle.base(J.str(J.obj(e), "path", "")).equalsIgnoreCase(Bundle.base(n))) diff = J.str(J.obj(e), "name", J.str(J.obj(e), "type", diff));
        if (d.song.timing.isEmpty()) { t.write(d.song, off); d.song.title = J.str(level, "title", b.name); d.song.artist = J.str(level, "artist", ""); music(b, n, d, file); }
        Part p = player("piano");
        for (JsonElement e : J.arr(o, "note_list")) {
            JsonObject x = J.obj(e);
            int kind = (int) J.num(x, "type", 0);
            if (kind == 4 || kind == 7) continue; // the beads of a drag: only its start is a hit
            double beat = J.num(x, "tick", 0) / base, at = t.ms(beat);
            p.notes.add(new Note(at + off, lane4(J.num(x, "x", 0) * 4), kind == 1 || kind == 2 ? t.ms(beat + J.num(x, "hold_tick", 0) / base) - at : 0, -1));
        }
        put(d, diff.toLowerCase(Locale.ROOT), p, 1.6);
    }

    // ---------------------------------------------------------------- lists of beats: Bestdori, USC

    private static void beats(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        String text = b.text(n);
        JsonElement root = JsonParser.parseString(text);
        JsonArray l;
        boolean usc = Bundle.ext(n).equals("usc") || root.isJsonObject() && root.getAsJsonObject().has("usc");
        double off = 0;
        if (root.isJsonArray()) l = root.getAsJsonArray();
        else { JsonObject o = J.obj(root); if (o.has("usc")) o = J.obj(o, "usc"); off = -J.num(o, "offset", 0) * 1000; l = J.arr(o, o.has("objects") ? "objects" : o.has("chart") ? "chart" : "notes"); }
        Tempo t = new Tempo();
        for (JsonElement e : l) if (J.str(J.obj(e), "type", "").equalsIgnoreCase("bpm")) t.bpm(J.num(J.obj(e), "beat", 0), J.num(J.obj(e), "bpm", 120));
        if (l.isEmpty()) throw new IllegalArgumentException("not a chart the mod knows");
        Draft d = song(songs, n, usc ? "Project Sekai" : "BanG Dream");
        t.write(d.song, off);
        d.song.title = Fnf.nice(Bundle.stem(Bundle.base(n)));
        d.stem(b.music(n), null);
        Part p = player("keytar").lanes(usc ? 6 : 7);
        for (JsonElement e : l) {
            JsonObject x = J.obj(e);
            String kind = J.str(x, "type", "").toLowerCase(Locale.ROOT);
            if (kind.equals("damage") || kind.equals("guide") || kind.equals("bpm")) continue;
            JsonArray c = J.arr(x, "connections");
            if (!c.isEmpty()) {
                double from = 1e9, to = -1e9, lane = 0;
                for (JsonElement q : c) { double beat = J.num(J.obj(q), "beat", 0); if (beat < from) { from = beat; lane = J.num(J.obj(q), "lane", 0); } to = Math.max(to, beat); }
                p.notes.add(new Note(t.ms(from) + off, lane(lane, usc), t.ms(to) - t.ms(from), -1));
            } else if (x.has("lane") && x.has("beat")) p.notes.add(new Note(t.ms(J.num(x, "beat", 0)) + off, lane(J.num(x, "lane", 0), usc), 0, -1));
        }
        put(d, "normal", p, 1.7);
    }
    private static int lane(double l, boolean usc) { return usc ? (int) Math.max(0, Math.min(5, Math.floor((l + 6) / 2))) : (int) Math.max(0, Math.min(6, Math.round(l))); }

    // ---------------------------------------------------------------- K-Shoot Mania 2

    private static void kson(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        JsonObject o = J.parse(b.text(n)), meta = J.obj(o, "meta"), bgm = J.obj(J.obj(o, "audio"), "bgm");
        Draft d = song(songs, Bundle.dir(n) + J.str(meta, "title", n), "K-Shoot Mania");
        Tempo t = new Tempo();
        for (JsonElement e : J.arr(J.obj(o, "beat"), "bpm")) if (e.isJsonArray()) t.bpm(J.num(e.getAsJsonArray(), 0, 0) / 240, J.num(e.getAsJsonArray(), 1, 120));
        double off = J.num(bgm, "offset", 0);
        if (d.song.timing.isEmpty()) { t.write(d.song, off); d.song.title = J.str(meta, "title", b.name); d.song.artist = J.str(meta, "artist", ""); music(b, n, d, J.str(bgm, "filename", null)); }
        Part p = player("dj_deck").lanes(6);
        JsonObject notes = J.obj(o, "note");
        int[][] at = {{1, 2, 3, 4}, {0, 5}};
        for (int g = 0; g < 2; g++) {
            JsonArray lanes = J.arr(notes, g == 0 ? "bt" : "fx");
            for (int i = 0; i < lanes.size() && i < at[g].length; i++) for (JsonElement e : lanes.get(i).isJsonArray() ? lanes.get(i).getAsJsonArray() : new JsonArray()) {
                double y = e.isJsonArray() ? J.num(e.getAsJsonArray(), 0, 0) : J.num(e, 0), len = e.isJsonArray() ? J.num(e.getAsJsonArray(), 1, 0) : 0, ms = t.ms(y / 240);
                p.notes.add(new Note(ms + off, at[g][i], len > 0 ? t.ms((y + len) / 240) - ms : 0, -1));
            }
        }
        JsonElement diff = meta.get("difficulty");
        put(d, diff != null && diff.isJsonPrimitive() && diff.getAsJsonPrimitive().isNumber() ? new String[]{"light", "challenge", "extended", "infinite"}[(int) Math.max(0, Math.min(3, J.num(diff, 0)))] : J.str(meta, "difficulty", "normal"), p, 1.6);
    }

    // ---------------------------------------------------------------- VR

    private static void synthRiders(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        JsonObject o = J.parse(b.text(n)), tracks = J.obj(o, "Track");
        Draft d = song(songs, n, "Synth Riders");
        d.song.title = J.str(o, "Name", b.name);
        d.song.artist = J.str(o, "Author", "");
        d.song.timing.add(new double[]{Math.max(0, J.num(o, "Offset", 0)), J.num(o, "BPM", 120)});
        music(b, n, d, J.str(o, "AudioName", null));
        for (String diff : tracks.keySet()) {
            Part p = player("laser_harp");
            JsonObject times = J.obj(tracks, diff);
            for (String k : times.keySet()) for (JsonElement e : J.arr(times, k)) {
                JsonArray at = J.arr(J.obj(e), "Position"), seg = J.arr(J.obj(e), "Segments");
                double z = J.num(at, 2, 0), end = z;
                for (JsonElement s : seg) if (s.isJsonArray()) end = Math.max(end, J.num(s.getAsJsonArray(), 2, 0));
                // twenty metres of track go by every second
                p.notes.add(new Note(z * 50, lane4((J.num(at, 0, 0) + .9) / 1.8 * 4), (end - z) * 50, -1));
            }
            if (!p.notes.isEmpty()) put(d, diff.toLowerCase(Locale.ROOT), p, 1.7);
        }
    }

    private static void audica(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        String desc = b.find(n, "song.desc");
        JsonObject o = J.parse(b.text(n)), info = desc == null ? new JsonObject() : J.parse(b.text(desc));
        Draft d = song(songs, Bundle.dir(n), "Audica");
        Tempo t = new Tempo();
        t.bpm(0, J.num(info, "tempo", 120));
        String mid = b.find(n, J.str(info, "midiFile", null));
        if (mid != null) try { t = new MidiFile(b.bytes(mid)).tempo; } catch (RuntimeException ignored) {}
        if (d.song.timing.isEmpty()) {
            t.write(d.song, 0);
            d.song.title = J.str(info, "title", b.name);
            d.song.artist = J.str(info, "artist", "");
            String m = null;
            for (String x : b.names()) if (Bundle.dir(x).equals(Bundle.dir(n)) && Bundle.ext(x).equals("mogg") && (m == null || !Bundle.base(x).contains("sustain") && !Bundle.base(x).contains("extras"))) m = x;
            if (m != null) { // a .mogg is an .ogg with a header in front
                byte[] raw = b.bytes(m);
                ByteBuffer h = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
                int at = raw.length > 8 && h.getInt(0) == 10 ? h.getInt(4) : -1;
                if (at > 0 && at < raw.length) { b.add(m + ".ogg", java.util.Arrays.copyOfRange(raw, at, raw.length)); d.stem(m + ".ogg", null); } else d.notes.add("The music of " + d.song.title + " is locked");
            } else d.stem(b.music(n), null);
        }
        Part p = player("launchpad");
        for (JsonElement e : J.arr(o, "cues")) {
            JsonObject x = J.obj(e);
            int kind = (int) J.num(x, "behavior", 0), pitch = (int) J.num(x, "pitch", 0);
            if (kind == 5 || kind == 7) continue; // beads of a chain, and things to dodge
            double beat = J.num(x, "tick", 0) / 480, at = t.ms(beat);
            int lane = kind == 6 ? pitch % 2 * 3 : lane4(pitch % 12 / 3.0);
            p.notes.add(new Note(at, lane, kind == 3 ? t.ms(beat + J.num(x, "tickLength", 0) / 480) - at : 0, -1));
        }
        put(d, Bundle.stem(Bundle.base(n)).toLowerCase(Locale.ROOT), p, 1.7);
    }

    // ---------------------------------------------------------------- Rhythia

    private static void rhythia(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        byte[] raw = b.bytes(n);
        ByteBuffer f = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        if (raw.length < 130 || f.getInt(0) != 0x6D2B5353) throw new IllegalArgumentException("not a Rhythia map");
        if (f.getShort(4) != 2) throw new IllegalArgumentException("that map is from an old version. Open and save it in Rhythia first");
        f.position(10 + 20);
        f.getInt();
        f.getInt();
        long count = f.getInt() & 0xFFFFFFFFL;
        int diff = f.get();
        f.getShort();
        boolean audio = f.get() != 0;
        f.get(); f.get();
        long[] at = new long[10];
        for (int i = 0; i < 10; i++) at[i] = f.getLong();
        str(f);
        String name = str(f);
        Draft d = song(songs, n, "Rhythia");
        int dash = name.indexOf(" - ");
        d.song.title = or(dash > 0 ? name.substring(dash + 3) : name, b.name);
        d.song.artist = dash > 0 ? name.substring(0, dash) : "";
        if (audio && at[2] > 0 && at[2] + at[3] <= raw.length) {
            byte[] a = java.util.Arrays.copyOfRange(raw, (int) at[2], (int) (at[2] + at[3]));
            String file = n + (a.length > 3 && a[0] == 'O' && a[1] == 'g' ? ".ogg" : ".mp3");
            b.add(file, a);
            d.stem(file, null);
        } else d.stem(b.music(n), null);
        // each marker: when, which kind, then a place in whole numbers or in fractions
        boolean kinds = at[9] != count * 7;
        int end = (int) Math.min(raw.length, at[8] + at[9]);
        f.position((int) at[8]);
        Part p = player("launchpad");
        int last = -1;
        double was = -1e9;
        for (long i = 0; i < count && f.position() + 7 <= end; i++) {
            double ms = f.getInt() & 0xFFFFFFFFL;
            if (kinds && f.get() != 0) break; // something other than a note: nothing after it can be placed
            boolean fine = f.get() != 0;
            double x = fine ? f.getFloat() : f.get(), y = fine ? f.getFloat() : f.get();
            int lane = (int) Math.max(0, Math.min(3, Math.round(x * 1.5)));
            if (lane == last && ms - was < 200) lane = (lane + (y > 1 ? 1 : 3)) % 4;
            p.notes.add(new Note(ms, lane, 0, -1));
            last = lane; was = ms;
        }
        put(d, new String[]{"normal", "easy", "medium", "hard", "logic", "tasukete"}[Math.max(0, Math.min(5, diff))], p, 1.6);
    }
    private static String str(ByteBuffer f) { byte[] s = new byte[f.getShort() & 0xFFFF]; f.get(s); return new String(s, StandardCharsets.UTF_8); }

    // ---------------------------------------------------------------- Deemo, Dynamix

    private static void deemo(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        JsonObject o = J.parse(b.text(n));
        Draft d = song(songs, Bundle.dir(n), "Deemo");
        if (d.song.stems.isEmpty()) { d.song.title = Bundle.dir(n).isEmpty() ? b.name : Fnf.nice(Bundle.base(Bundle.dir(n).replaceAll("/$", ""))); d.stem(b.music(n), null); }
        Part p = player("piano");
        for (JsonElement e : J.arr(o, "notes")) { JsonObject x = J.obj(e); double at = J.num(x, "pos", 0); if (Math.abs(at) <= 2) p.notes.add(new Note(J.num(x, "_time", 0) * 1000, lane4(at + 2), 0, -1)); }
        String s = Bundle.stem(Bundle.base(n)).toLowerCase(Locale.ROOT);
        put(d, s.contains("easy") ? "easy" : s.contains("normal") ? "normal" : s.contains("hard") ? "hard" : s, p, 1.6);
    }

    private static void dynamix(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Element r = Scores.xml(b.bytes(n));
        Draft d = song(songs, Bundle.dir(n), "Dynamix");
        double bpm = Scores.num(r, "m_barPerMin", 30) * 4, bar = 240000 / bpm, off = -Scores.num(r, "m_timeOffset", 0) * bar;
        if (d.song.timing.isEmpty()) { d.song.timing.add(new double[]{off, bpm}); d.song.title = Fnf.nice(Scores.text(r, "m_path", Bundle.stem(Bundle.base(n)))); d.stem(b.music(n), null); }
        Part p = player("violin");
        for (Element g : Scores.kids(r, "m_notes")) {
            List<Element> l = Scores.kids(Scores.kid(g, "m_notes"), "CMapNoteAsset");
            Map<String, Double> ends = new HashMap<>();
            for (Element e : l) if (Scores.text(e, "m_type", "").equals("SUB")) ends.put(Scores.text(e, "m_id", ""), Scores.num(e, "m_time", 0));
            for (Element e : l) {
                String kind = Scores.text(e, "m_type", "NORMAL");
                if (kind.equals("SUB")) continue;
                double t = Scores.num(e, "m_time", 0), end = kind.equals("HOLD") ? ends.getOrDefault(Scores.text(e, "m_subId", ""), t) : t;
                p.notes.add(new Note(t * bar + off, lane4((Scores.num(e, "m_position", 0) + Scores.num(e, "m_width", 1) / 2) / 5 * 4), (end - t) * bar, -1));
            }
        }
        put(d, Bundle.stem(Bundle.base(n)).replaceAll(".*_", "").toLowerCase(Locale.ROOT), p, 1.6);
    }

    // ---------------------------------------------------------------- Rocksmith

    private static void rocksmith(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        Element r = Scores.xml(b.bytes(n));
        String kind = Scores.text(r, "arrangement", "Lead");
        if (kind.toLowerCase(Locale.ROOT).matches(".*(vocal|showlight).*")) return;
        Draft d = song(songs, Bundle.dir(n) + Scores.text(r, "title", ""), "Rocksmith");
        double off = 0;
        if (d.song.timing.isEmpty()) {
            d.song.timing.add(new double[]{Scores.num(r, "startBeat", 0) * 1000, Scores.num(r, "averageTempo", 120)});
            d.song.title = Scores.text(r, "title", b.name);
            d.song.artist = Scores.text(r, "artistName", "");
            d.stem(b.music(n), null);
        }
        Element best = null;
        int most = -1;
        for (Element l : Scores.kids(Scores.kid(r, "levels"), "level")) { int c = Scores.kids(Scores.kid(l, "notes"), "note").size() + Scores.kids(Scores.kid(l, "chords"), "chord").size(); if (c > most) { most = c; best = l; } }
        // simple files have every note at one level; others spread a phrase's levels out, and then the fullest one is taken
        boolean bass = kind.toLowerCase(Locale.ROOT).contains("bass");
        Part p = player(bass ? "bass_guitar" : "electric_guitar").lanes(bass ? 4 : 6);
        for (Element e : Scores.kids(Scores.kid(best, "notes"), "note")) p.notes.add(new Note(Scores.attr(e, "time", 0) * 1000 + off, (int) Scores.attr(e, "string", 0), Scores.attr(e, "sustain", 0) * 1000, -1));
        for (Element e : Scores.kids(Scores.kid(best, "chords"), "chord")) {
            List<Element> in = Scores.kids(e, "chordNote");
            double at = Scores.attr(e, "time", 0) * 1000;
            if (in.isEmpty()) { p.notes.add(new Note(at, 1, 0, -1)); p.notes.add(new Note(at, 2, 0, -1)); }
            for (int i = 0; i < in.size() && i < 2; i++) p.notes.add(new Note(at, (int) Scores.attr(in.get(i), "string", 0), Scores.attr(in.get(i), "sustain", 0) * 1000, -1));
        }
        put(d, kind.toLowerCase(Locale.ROOT), p, 1.5);
    }

    // ---------------------------------------------------------------- O2Jam

    private static void o2jam(Bundle b, String n, Map<String, Draft> songs) throws Exception {
        byte[] raw = b.bytes(n);
        ByteBuffer f = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        if (raw.length < 300 || raw[4] != 'o' || raw[5] != 'j' || raw[6] != 'n') throw new IllegalArgumentException("not an O2Jam song");
        double bpm = f.getFloat(16);
        Map<Integer, String> sounds = new HashMap<>();
        String ojm = b.find(n, text(raw, 236, 32));
        if (ojm == null) ojm = b.find(n, Bundle.stem(Bundle.base(n)) + ".ojm");
        String trouble = null;
        if (ojm != null) try { ojm(b, ojm, sounds); } catch (Exception e) { trouble = e.getMessage(); }
        String[] names = {"easy", "normal", "hard"};
        // the three difficulties can have different background music, so each keeps its own sounds; the fullest one is used
        Draft d = song(songs, n, "O2Jam");
        d.song.title = or(text(raw, 108, 64), b.name);
        d.song.artist = text(raw, 172, 32);
        if (trouble != null) d.notes.add(d.song.title + ": " + trouble);
        for (int k = 0; k < 3; k++) {
            int at = f.getInt(284 + k * 4), packs = f.getInt(64 + k * 4), end = k < 2 ? f.getInt(288 + k * 4) : f.getInt(296);
            if (packs <= 0 || at < 300 || at >= raw.length) continue;
            List<double[]> events = new ArrayList<>(); // beat, channel, value, kind
            Map<Integer, Double> sizes = new HashMap<>();
            Tempo t = new Tempo();
            t.bpm(0, bpm);
            List<int[]> list = new ArrayList<>();
            int bars = 0;
            for (int i = 0, q = at; i < packs && q + 8 <= raw.length; i++) {
                int bar = f.getInt(q), ch = f.getShort(q + 4), c = f.getShort(q + 6) & 0xFFFF;
                list.add(new int[]{bar, ch, c, q + 8});
                bars = Math.max(bars, bar);
                if (ch == 0 && c > 0 && q + 12 <= raw.length) sizes.put(bar, (double) f.getFloat(q + 8));
                q += 8 + c * 4;
            }
            if (bars > 20000) throw new IllegalArgumentException("the file is damaged");
            double[] start = new double[bars + 2];
            for (int i = 0; i <= bars; i++) start[i + 1] = start[i] + 4 * Math.max(.01, Math.min(4, sizes.getOrDefault(i, 1.0)));
            for (int[] x : list) for (int i = 0; i < x[2]; i++) {
                int q = x[3] + i * 4;
                if (q + 4 > raw.length || x[1] == 0) continue;
                double beat = start[x[0]] + (start[x[0] + 1] - start[x[0]]) * i / x[2];
                if (x[1] == 1) { double v = f.getFloat(q); if (v > 0) t.bpm(beat, v); continue; }
                int v = f.getShort(q);
                if (v != 0) events.add(new double[]{beat, x[1], v, raw[q + 3]});
            }
            Part p = player("keytar").lanes(7);
            events.sort(java.util.Comparator.comparingDouble(e -> e[0]));
            double[] held = new double[7];
            java.util.Arrays.fill(held, -1);
            List<Draft.Clip> clips = new ArrayList<>();
            for (double[] e : events) {
                double ms = t.ms(e[0]);
                int ch = (int) e[1] - 2, kind = (int) e[3] % 8;
                String s = sounds.get((int) e[2] - 1 + (kind >= 4 ? 1000 : 0));
                if (ch >= 0 && ch < 7) {
                    if (kind % 4 == 2) held[ch] = ms;
                    else if (kind % 4 == 3) { if (held[ch] >= 0) p.notes.add(new Note(held[ch], ch, ms - held[ch], -1)); held[ch] = -1; continue; }
                    else p.notes.add(new Note(ms, ch, 0, -1));
                }
                if (s != null) clips.add(new Draft.Clip(ms, s, 0));
            }
            put(d, names[k], p, 1.8);
            d.clips.clear();
            d.clips.addAll(clips);
            if (d.song.timing.isEmpty()) t.write(d.song, 0);
        }
        if (sounds.isEmpty()) d.stem(b.music(n), null);
    }
    private static String text(byte[] d, int at, int n) {
        int e = at;
        while (e < at + n && d[e] != 0) e++;
        byte[] s = java.util.Arrays.copyOfRange(d, at, e);
        for (String c : new String[]{"UTF-8", "EUC-KR", "GB18030"}) try { return Charset.forName(c).newDecoder().decode(ByteBuffer.wrap(s)).toString().trim(); } catch (java.nio.charset.CharacterCodingException | IllegalArgumentException ignored) {}
        return new String(s, StandardCharsets.ISO_8859_1).trim();
    }
    /** The sounds of a song: number, name in the bundle. Background sounds count from 1000. */
    private static void ojm(Bundle b, String n, Map<Integer, String> out) throws Exception {
        byte[] d = b.bytes(n);
        ByteBuffer f = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        if (d.length < 28 || d[0] != 'M' || d[1] != '3' || d[2] != '0') throw new IllegalArgumentException("its music is in a kind of .ojm the mod can't open");
        int how = f.getInt(8), count = f.getInt(12), at = f.getInt(16);
        byte[] key = (how == 16 ? "nami" : how == 32 ? "0412" : "\0\0\0\0").getBytes(StandardCharsets.ISO_8859_1);
        for (int i = 0; i < count && at + 52 <= d.length; i++) {
            int size = f.getInt(at + 32), codec = f.getShort(at + 36), ref = f.getShort(at + 44);
            if (size < 0 || at + 52 + size > d.length) break;
            byte[] s = java.util.Arrays.copyOfRange(d, at + 52, at + 52 + size);
            for (int k = 0; k + 3 < s.length; k += 4) for (int j = 0; j < 4; j++) s[k + j] ^= key[j];
            int id = codec == 0 ? 1000 + ref : ref;
            String name = n + "." + id + ".ogg";
            b.add(name, s);
            out.put(id, name);
            at += 52 + size;
        }
    }
    private Games() {}
}
