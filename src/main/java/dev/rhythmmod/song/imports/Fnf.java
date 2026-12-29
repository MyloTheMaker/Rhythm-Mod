package dev.rhythmmod.song.imports;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Friday Night Funkin': the old chart files every engine started from (Psych, Kade, Forever...), Psych 1.0, the current base game
 * (-chart.json + -metadata.json, also inside .fnfc) and Codename Engine. Audio is Inst + Voices, beside the chart or in songs/name/.
 */
final class Fnf {
    static final String YOU = "player", THEM = "opponent", GF = "gf";
    private static final String[] DIFFS = {"easy", "normal", "hard", "erect", "nightmare"};

    static void read(Bundle b, Set<String> taken, List<Draft> out, List<String> problems) {
        Map<String, Draft> songs = new LinkedHashMap<>();
        Mods[] mod = {null}; // only for bundles with FNF charts in them
        for (String n : b.charts()) {
            if (!Bundle.ext(n).equals("json") || taken.contains(n)) continue;
            String base = Bundle.stem(Bundle.base(n)).toLowerCase(Locale.ROOT);
            if (base.contains("metadata") || base.equals("events") || base.equals("meta") || base.equals("manifest") || base.equals("pack")) continue;
            Importer.attempt(n, problems, () -> {
                String t = b.text(n);
                if (t.length() < 20 || !(t.contains("sectionNotes") || t.contains("\"scrollSpeed\"") || t.contains("strumLines"))) return;
                JsonObject o = J.parse(t);
                if (mod[0] == null) mod[0] = new Mods(b);
                Mods mods = mod[0];
                if (o.has("strumLines")) { if (codename(b, n, o, songs, mods)) taken.add(n); }
                else if (o.has("scrollSpeed") && o.get("notes") != null && o.get("notes").isJsonObject()) { base(b, n, o, songs, mods); taken.add(n); }
                else if (t.contains("sectionNotes") && legacy(b, n, o, songs, mods)) taken.add(n);
            });
        }
        weeks(b, songs, problems);
        for (Map.Entry<String, Draft> e : songs.entrySet()) if (mod[0] != null) scripts(b, e.getKey(), e.getValue(), mod[0], problems);
        for (Draft d : songs.values()) {
            LinkedHashMap<String, Chart> sorted = new LinkedHashMap<>();
            for (String k : DIFFS) if (d.song.charts.containsKey(k)) sorted.put(k, d.song.charts.remove(k));
            sorted.putAll(d.song.charts);
            d.song.charts.clear();
            d.song.charts.putAll(sorted);
            if (d.song.stems.isEmpty()) d.notes.add("Couldn't find Inst.ogg for " + d.song.title + ": put it beside the chart and import again");
            out.add(d);
        }
    }

    /**
     * Which week every song belongs to. Psych: weeks/NAME.json and weekList.txt; base game: data/levels/NAME.json; Codename: data/weeks/weeks/NAME.xml;
     * older engines: data/freeplaySonglist.txt. Songs in no week go under the mod's own name.
     */
    private static void weeks(Bundle b, Map<String, Draft> songs, List<String> problems) {
        if (songs.isEmpty() || b.only != null) return;
        record Week(String title, List<String> songs, int order) {}
        List<Week> weeks = new ArrayList<>();
        List<String> order = new ArrayList<>();
        String mod = null;
        for (String n : b.names()) {
            String low = n.toLowerCase(Locale.ROOT), base = Bundle.base(low);
            if (base.equals("weeklist.txt") || base.equals("weeks.txt")) Importer.attempt(n, problems, () -> b.text(n).lines().map(String::trim).filter(l -> !l.isEmpty()).forEach(order::add));
            if (mod == null && (base.equals("_polymod_meta.json") || base.equals("pack.json"))) try { JsonObject o = J.parse(b.text(n)); mod = J.str(o, "title", J.str(o, "name", null)); } catch (Exception ignored) {}
        }
        for (String n : b.names()) {
            String low = n.toLowerCase(Locale.ROOT), id = Bundle.stem(Bundle.base(n));
            boolean psych = low.matches("(.*/)?weeks/[^/]+\\.json"), level = low.matches("(.*/)?data/(ui/)?levels/[^/]+\\.json"), cne = low.matches("(.*/)?weeks/weeks/[^/]+\\.xml");
            if (psych || level) try {
                JsonObject o = J.parse(b.text(n));
                List<String> l = new ArrayList<>();
                for (JsonElement e : J.arr(o, "songs")) { if (e.isJsonArray() && !e.getAsJsonArray().isEmpty()) l.add(e.getAsJsonArray().get(0).getAsString()); else if (e.isJsonPrimitive()) l.add(e.getAsString()); }
                String story = J.str(o, "storyName", ""), name = level ? J.str(o, "name", id) : J.str(o, "weekName", id);
                if (!story.isBlank() && !story.equalsIgnoreCase(name)) name += ": " + story;
                int at = order.indexOf(id);
                if (!l.isEmpty()) weeks.add(new Week(nice(name), l, at < 0 ? 500 + weeks.size() : at));
            } catch (Exception ignored) { /* some other file with that name */ }
            if (cne) try {
                String t = b.text(n);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("<song[^>]*>([^<]+)</song>").matcher(t), nm = java.util.regex.Pattern.compile("<week[^>]*\\bname=\"([^\"]*)\"").matcher(t);
                List<String> l = new ArrayList<>();
                while (m.find()) l.add(m.group(1).trim());
                int at = order.indexOf(id);
                if (!l.isEmpty()) weeks.add(new Week(nm.find() && !nm.group(1).isBlank() ? nm.group(1) : nice(id), l, at < 0 ? 500 + weeks.size() : at));
            } catch (java.io.IOException ignored) {}
            if (Bundle.base(low).equals("freeplaysonglist.txt")) try {
                Map<Integer, List<String>> by = new java.util.TreeMap<>();
                for (String l : b.text(n).lines().toList()) { String[] a = l.split(":"); if (!a[0].isBlank()) by.computeIfAbsent(a.length > 2 ? (int) Deltarune.num(a[2], -1) : -1, k -> new ArrayList<>()).add(a[0].trim()); }
                by.forEach((k, l) -> { if (k >= 0) weeks.add(new Week(k == 0 ? "Tutorial" : "Week " + k, l, 900 + k)); });
            } catch (java.io.IOException ignored) {}
        }
        weeks.sort(java.util.Comparator.comparingInt(Week::order));
        if (songs.size() < 2 && weeks.isEmpty()) return;
        String all = mod == null || mod.isBlank() ? b.name : mod;
        int loose = 0;
        next:
        for (Map.Entry<String, Draft> e : songs.entrySet()) {
            Draft d = e.getValue();
            String title = Bundle.plain(d.song.title), folder = e.getKey().replaceFirst("\\|.*$", "");
            if (!folder.endsWith("/")) folder = Bundle.dir(folder);
            String dir = folder.isEmpty() ? "" : Bundle.plain(Bundle.base(folder.substring(0, folder.length() - 1)));
            for (int w = 0; w < weeks.size(); w++) for (int i = 0; i < weeks.get(w).songs.size(); i++) {
                String s = Bundle.plain(weeks.get(w).songs.get(i));
                if (!s.equals(title) && !s.equals(dir)) continue;
                d.song.pack = weeks.get(w).title.equalsIgnoreCase(all) ? all : all + " / " + weeks.get(w).title;
                d.song.order = w * 100 + i;
                continue next;
            }
            d.song.pack = weeks.isEmpty() ? all : all + " / Freeplay";
            d.song.order = 100_000 + loose++;
        }
    }

    private static Part you() { return new Part(YOU, "Player", "microphone"); }
    private static Part them() { return new Part(THEM, "Opponent", "microphone"); }

    /** {"song": {"notes": [{"sectionNotes": [[time, direction, hold]], "mustHitSection": true}]}} */
    private static boolean legacy(Bundle b, String n, JsonObject o, Map<String, Draft> songs, Mods mods) {
        JsonObject s = o.get("song") != null && o.get("song").isJsonObject() ? J.obj(o, "song") : o;
        if (J.arr(s, "notes").isEmpty()) return false;
        String format = J.str(s, "format", J.str(o, "format", ""));
        boolean direct = format.startsWith("psych_v1"); // lanes already say whose they are, instead of depending on the section
        String title = J.str(s, "song", Bundle.stem(Bundle.base(n))), file = Bundle.stem(Bundle.base(n)), diff = "normal", folder = Bundle.dir(n);
        String fl = file.toLowerCase(Locale.ROOT);
        String folderName = folder.isEmpty() ? "" : Bundle.base(folder.substring(0, folder.length() - 1)).toLowerCase(Locale.ROOT);
        if (!folderName.isEmpty() && fl.startsWith(folderName + "-")) diff = fl.substring(folderName.length() + 1);
        else {
            String tl = title.toLowerCase(Locale.ROOT).replace(' ', '-');
            if (fl.startsWith(tl + "-")) diff = fl.substring(tl.length() + 1);
            else for (String k : DIFFS) if (fl.endsWith("-" + k) || fl.equals(k)) diff = k;
        }
        if (diff.isBlank()) diff = "normal";
        Draft d = songs.computeIfAbsent(folder + "|" + Bundle.plain(title), k -> new Draft("Friday Night Funkin'"));
        d.song.title = nice(title);
        d.song.artist = J.str(s, "artist", d.song.artist);
        int keys = (int) J.num(s, "keyCount", J.num(s, "mania", -1) > 0 && !s.has("keyCount") ? J.num(s, "mania", 3) + 1 : 4);
        if (keys < 1 || keys > 18) keys = 4;
        Part you = you().lanes(keys), them = them().lanes(keys);
        double bpm = J.num(s, "bpm", 120), t = 0;
        boolean first = d.song.timing.isEmpty();
        if (first) d.song.timing.add(new double[]{0, bpm});
        int side = -1;
        List<Cue> cues = new ArrayList<>();
        String p1 = Mods.name(J.str(s, "player1", "")), p2 = Mods.name(J.str(s, "player2", ""));
        if (!p1.isBlank()) you.name = p1;
        if (!p2.isBlank()) them.name = p2;
        String[] sings = {null, null};
        for (JsonElement e : J.arr(s, "notes")) {
            JsonObject sec = J.obj(e);
            boolean must = J.yes(sec, "mustHitSection");
            if (J.yes(sec, "changeBPM") && J.num(sec, "bpm", 0) > 0 && J.num(sec, "bpm", 0) != bpm) {
                bpm = J.num(sec, "bpm", bpm);
                if (first) d.song.timing.add(new double[]{t, bpm});
            }
            if (first && side != (must ? 0 : 1)) d.song.focus.add(new double[]{t, side = must ? 0 : 1});
            for (JsonElement ne : J.arr(sec, "sectionNotes")) {
                if (!ne.isJsonArray()) continue;
                JsonArray a = ne.getAsJsonArray();
                int dir = (int) J.num(a, 1, -1);
                if (dir < 0) { List<String> v = Mods.values(a); if (first && v.size() > 2) mods.event(J.num(a, 0, 0), v.get(2), v.subList(3, v.size()), cues); continue; } // an event
                String type = a.size() > 3 && a.get(3).isJsonPrimitive() ? a.get(3).getAsString() : "";
                Kind kind = mods.kind(type);
                if (kind == Kind.NORMAL && J.yes(sec, "altAnim") && !must) kind = Kind.ALT;
                boolean mine = direct ? dir < keys : must == (dir % (keys * 2) < keys);
                // somebody else singing on the same track
                String who = Mods.singer(type);
                if (who == null && J.yes(sec, "gfSection") && dir % (keys * 2) < keys) who = "Girlfriend";
                if (first && !kind.avoid() && !java.util.Objects.equals(who, sings[mine ? 0 : 1])) { sings[mine ? 0 : 1] = who; cues.add(new Cue(J.num(a, 0, 0) - 60, "singer", mine ? YOU : THEM, who == null ? "" : who, 0, 0)); }
                (mine ? you : them).notes.add(new Note(J.num(a, 0, 0), dir % keys, J.num(a, 2, 0), -1, kind));
            }
            double beats = sec.has("sectionBeats") && J.num(sec, "sectionBeats", 4) > 0 ? J.num(sec, "sectionBeats", 4) : J.num(sec, "lengthInSteps", 16) / 4;
            t += beats * 60000 / bpm;
        }
        Chart c = new Chart();
        c.speed = speed(J.num(s, "speed", 1));
        if (first) mods.psych(J.arr(s, "events"), cues);
        if (first) Mods.finish(d.song, cues);
        if (!you.notes.isEmpty()) c.add(you);
        if (!them.notes.isEmpty()) c.add(them);
        d.song.charts.put(diff, c);
        if (d.song.stems.isEmpty()) audio(b, n, d, title, file);
        return true;
    }

    /** The current base game: notes per difficulty, song details in a second file. */
    private static void base(Bundle b, String n, JsonObject o, Map<String, Draft> songs, Mods mods) throws Exception {
        String metaName = n.replaceFirst("(?i)-chart", "-metadata");
        JsonObject m = !metaName.equals(n) && b.has(metaName) ? J.parse(b.text(metaName)) : new JsonObject();
        String title = J.str(m, "songName", nice(Bundle.stem(Bundle.base(n)).replaceFirst("(?i)-chart.*", "")));
        String variation = Bundle.stem(Bundle.base(n)).replaceFirst("(?i)^.*-chart-?", "");
        Draft d = songs.computeIfAbsent(n, k -> new Draft("Friday Night Funkin'"));
        d.song.title = variation.isEmpty() || title.toLowerCase(Locale.ROOT).contains(variation.toLowerCase(Locale.ROOT)) ? title : title + " (" + variation + ")";
        d.song.artist = J.str(m, "artist", "");
        for (JsonElement e : J.arr(m, "timeChanges")) d.song.timing.add(new double[]{J.num(J.obj(e), "t", 0), J.num(J.obj(e), "bpm", 120)});
        List<Cue> cues = new ArrayList<>();
        for (JsonElement e : J.arr(o, "events")) {
            JsonObject ev = J.obj(e);
            if (!J.str(ev, "e", "").equals("FocusCamera")) { mods.base(J.num(ev, "t", 0), J.str(ev, "e", ""), ev.get("v"), 15000 / d.song.bpmAt(J.num(ev, "t", 0)), cues); continue; }
            JsonElement v = ev.get("v");
            double who = v != null && v.isJsonObject() ? J.num(v.getAsJsonObject(), "char", 0) : J.num(v, 0);
            if (who == 0 || who == 1) d.song.focus.add(new double[]{J.num(ev, "t", 0), who});
        }
        Mods.finish(d.song, cues);
        JsonObject who = J.obj(J.obj(m, "playData"), "characters");
        JsonElement sp = o.get("scrollSpeed");
        for (Map.Entry<String, JsonElement> e : J.obj(o, "notes").entrySet()) {
            if (!e.getValue().isJsonArray()) continue;
            Part you = you(), them = them();
            if (!J.str(who, "player", "").isEmpty()) you.name = Mods.name(J.str(who, "player", ""));
            if (!J.str(who, "opponent", "").isEmpty()) them.name = Mods.name(J.str(who, "opponent", ""));
            for (JsonElement ne : e.getValue().getAsJsonArray()) {
                JsonObject x = J.obj(ne);
                int dir = (int) J.num(x, "d", -1);
                if (dir < 0) continue;
                (dir % 8 < 4 ? you : them).notes.add(new Note(J.num(x, "t", 0), dir % 4, J.num(x, "l", 0), -1, mods.kind(J.str(x, "k", ""))));
            }
            Chart c = new Chart();
            c.speed = speed(sp != null && sp.isJsonObject() ? J.num(sp.getAsJsonObject(), e.getKey(), J.num(sp.getAsJsonObject(), "default", 1)) : J.num(sp, 1));
            if (!you.notes.isEmpty()) c.add(you);
            if (!them.notes.isEmpty()) c.add(them);
            d.song.charts.put(e.getKey().toLowerCase(Locale.ROOT), c);
        }
        audio(b, n, d, title, variation);
        double off = J.num(J.obj(m, "offsets"), "instrumental", 0);
        if (off != 0) shift(d, off);
    }

    /** Codename Engine: songs/name/charts/hard.json, with songs/name/meta.json and songs/name/song/Inst.ogg */
    private static boolean codename(Bundle b, String n, JsonObject o, Map<String, Draft> songs, Mods mods) throws Exception {
        if (J.arr(o, "strumLines").isEmpty()) return false;
        String dir = Bundle.dir(n), root = dir.replaceFirst("(?i)charts/$", "");
        JsonObject m = J.obj(o, "meta");
        if (b.has(root + "meta.json")) m = J.parse(b.text(root + "meta.json"));
        String title = J.str(m, "displayName", J.str(m, "name", root.isEmpty() ? b.name : Bundle.base(root.substring(0, root.length() - 1))));
        Draft d = songs.computeIfAbsent(root + "|codename", k -> new Draft("Friday Night Funkin'"));
        d.song.title = nice(title);
        if (d.song.timing.isEmpty()) {
            d.song.timing.add(new double[]{0, J.num(m, "bpm", 100)});
            List<Cue> cues = new ArrayList<>();
            for (JsonElement e : J.arr(o, "events")) {
                JsonObject ev = J.obj(e);
                JsonArray p = J.arr(ev, "params");
                if (J.str(ev, "name", "").equals("BPM Change")) d.song.timing.add(new double[]{J.num(ev, "time", 0), J.num(p, 0, 100)});
                if (J.str(ev, "name", "").equals("Camera Movement") && J.num(p, 0, 9) <= 1) d.song.focus.add(new double[]{J.num(ev, "time", 0), J.num(p, 0, 0) == 0 ? 1 : 0});
                mods.event(J.num(ev, "time", 0), J.str(ev, "name", ""), Mods.values(p), cues);
            }
            Mods.finish(d.song, cues);
        }
        Chart c = new Chart();
        c.speed = speed(J.num(o, "scrollSpeed", 1));
        for (JsonElement e : J.arr(o, "strumLines")) {
            JsonObject line = J.obj(e);
            int type = (int) J.num(line, "type", 0), keys = (int) J.num(line, "keyCount", 4);
            String id = type == 1 ? YOU : type == 0 ? THEM : GF;
            Part p = c.parts.computeIfAbsent(id, k -> type == 1 ? you() : type == 0 ? them() : new Part(GF, "Girlfriend", "microphone")).lanes(keys);
            for (JsonElement ne : J.arr(line, "notes")) {
                JsonObject x = J.obj(ne);
                JsonArray types = J.arr(o, "noteTypes");
                int ty = (int) J.num(x, "type", 0);
                Kind kind = ty > 0 && ty <= types.size() && types.get(ty - 1).isJsonPrimitive() ? mods.kind(types.get(ty - 1).getAsString()) : Kind.NORMAL;
                p.notes.add(new Note(J.num(x, "time", 0), (int) J.num(x, "id", 0), J.num(x, "sLen", 0), -1, kind));
            }
        }
        d.song.charts.put(Bundle.stem(Bundle.base(n)).toLowerCase(Locale.ROOT), c);
        if (d.song.stems.isEmpty()) audio(b, n, d, root.isEmpty() ? title : Bundle.base(root.substring(0, root.length() - 1)), "");
        return true;
    }

    private static void audio(Bundle b, String chart, Draft d, String title, String variation) {
        String dir = Bundle.dir(chart), folder = dir.isEmpty() ? "" : Bundle.base(dir.substring(0, dir.length() - 1));
        List<String> insts = new ArrayList<>();
        for (String n : b.names()) if (Bundle.audio(n) && Bundle.base(n).toLowerCase(Locale.ROOT).startsWith("inst")) insts.add(n);
        String want = Bundle.plain(title), wantFolder = Bundle.plain(folder), inst = null;
        int best = -1;
        for (String n : insts) {
            int score = 0;
            if (Bundle.dir(n).equalsIgnoreCase(dir)) score += 50;
            for (String seg : Bundle.dir(n).split("/")) { String p = Bundle.plain(seg); if (!p.isEmpty() && (p.equals(want) || p.equals(wantFolder))) score += 30; }
            if (insts.size() == 1) score += 5;
            String st = Bundle.stem(Bundle.base(n)).toLowerCase(Locale.ROOT);
            boolean varied = !variation.isEmpty() && st.endsWith("-" + variation.toLowerCase(Locale.ROOT));
            if (score > 0) score += varied ? 8 : st.equals("inst") ? 4 : 0;
            if (score > best) { best = score; inst = n; }
        }
        if (inst == null || best <= 0) return;
        d.stem(inst, null);
        String at = Bundle.dir(inst), tail = Bundle.stem(Bundle.base(inst)).toLowerCase(Locale.ROOT).replaceFirst("^inst", "");
        List<String> voices = new ArrayList<>();
        for (String n : b.audioIn(at)) if (Bundle.base(n).toLowerCase(Locale.ROOT).startsWith("voices")) voices.add(n);
        if (!tail.isEmpty() && voices.stream().anyMatch(v -> Bundle.stem(v).toLowerCase(Locale.ROOT).endsWith(tail))) voices.removeIf(v -> !Bundle.stem(v).toLowerCase(Locale.ROOT).endsWith(tail));
        else if (tail.isEmpty()) voices.removeIf(v -> Bundle.stem(v).toLowerCase(Locale.ROOT).matches(".*-(erect|pico|bf)$") && voices.size() > 2 && !Bundle.stem(v).toLowerCase(Locale.ROOT).endsWith("voices-bf"));
        boolean single = voices.size() == 1;
        for (String v : voices) {
            String s = Bundle.stem(Bundle.base(v)).toLowerCase(Locale.ROOT);
            if (!single && s.equals("voices")) continue; // the same singing again, unsplit
            boolean mine = s.contains("player") || s.contains("-bf") || s.contains("-boyfriend") || s.startsWith("voices-pico");
            d.stem(v, single ? YOU : mine ? YOU : THEM);
        }
    }

    private static void shift(Draft d, double ms) {
        for (Chart c : d.song.charts.values()) for (Part p : c.parts.values()) p.notes.replaceAll(x -> x.at(x.time() + ms));
        d.song.cues.replaceAll(c -> c.at(c.time() + ms));
        d.song.timing.forEach(t -> t[0] += ms);
        d.song.focus.forEach(t -> t[0] += ms);
    }
    /** events.json and scripts lying with a song. */
    private static void scripts(Bundle b, String key, Draft d, Mods mods, List<String> problems) {
        String home = key.replaceFirst("\\|.*$", ""), dir = home.endsWith("/") || home.isEmpty() ? home : Bundle.dir(home), folder = dir.isEmpty() ? "" : Bundle.plain(Bundle.base(dir.substring(0, dir.length() - 1))), title = Bundle.plain(d.song.title);
        if (!d.song.charts.isEmpty()) mods.scroll = d.song.charts.values().iterator().next().speed;
        List<Cue> cues = new ArrayList<>();
        List<String> lore = new ArrayList<>();
        for (String n : b.names()) {
            String low = n.toLowerCase(Locale.ROOT), at = Bundle.dir(n);
            boolean here = !dir.isEmpty() && at.regionMatches(true, 0, dir, 0, dir.length());
            if (!here && !at.isEmpty()) { String in = Bundle.plain(Bundle.base(at.substring(0, at.length() - 1))); here = in.equals(title) || !folder.isEmpty() && in.equals(folder); if (!here) for (String seg : at.split("/")) here |= low.contains("songs/") && Bundle.plain(seg).equals(folder.isEmpty() ? title : folder); }
            if (dir.isEmpty() && at.isEmpty()) here = true;
            if (!here) continue;
            lore.add(n);
            if (Bundle.base(low).equals("events.json")) Importer.attempt(n, problems, () -> { JsonObject o = J.parse(b.text(n)); JsonObject s = o.get("song") != null && o.get("song").isJsonObject() ? J.obj(o, "song") : o; mods.psych(J.arr(s, "events"), cues); for (JsonElement e : J.arr(s, "notes")) for (JsonElement x : J.arr(J.obj(e), "sectionNotes")) if (x.isJsonArray() && J.num(x.getAsJsonArray(), 1, 0) < 0) { List<String> v = Mods.values(x); if (v.size() > 2) mods.event(J.num(x.getAsJsonArray(), 0, 0), v.get(2), v.subList(3, v.size()), cues); } });
            else if (low.endsWith(".lua") || low.endsWith(".hx") || low.endsWith(".hxc") || low.endsWith(".hscript")) Importer.attempt(n, problems, () -> mods.song(n, d.song, cues));
        }
        // the current base game keeps a song's script in scripts/songs, named after it
        for (String n : b.names()) if (n.toLowerCase(Locale.ROOT).matches("(.*/)?scripts/songs/[^/]+\\.hxc?") && Bundle.plain(Bundle.stem(Bundle.base(n))).equals(title)) { lore.add(n); Importer.attempt(n, problems, () -> mods.song(n, d.song, cues)); }
        Lore.read(b, d, lore, folder, problems);
        Mods.finish(d.song, cues);
        Mods.pictures(d.song);
        long shown = d.song.cues.stream().filter(c -> !c.type().equals("section")).count();
        if (shown > 0) d.notes.add(d.song.title + ": understood " + shown + " mod events" + (mods.unknown.isEmpty() ? "" : ", but not " + String.join(", ", mods.unknown.stream().limit(4).toList())));
    }
    private static double speed(double s) { return Math.max(.5, Math.min(4, s <= 0 ? 1 : s)); }
    static String nice(String s) {
        StringBuilder o = new StringBuilder();
        for (String w : s.replace('-', ' ').replace('_', ' ').trim().split(" +")) if (!w.isEmpty()) o.append(o.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return o.toString();
    }
    private Fnf() {}
}
