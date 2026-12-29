package dev.rhythmmod.song.imports;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Song;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out what a Friday Night Funkin' mod does besides its notes: events, special note types, and the simple parts of its Lua and Haxe scripts
 * ("at step 128, flash white"). Nothing is ever run; the scripts are only read. What can't be understood is left out and reported.
 */
final class Mods {
    private final Bundle b;
    /** note type: what its script says it does */
    private final Map<String, Kind> types = new HashMap<>();
    /** made-up events: what their script does */
    private final Map<String, List<Cue>> events = new HashMap<>();
    private final Map<String, String> files = new HashMap<>();
    /** how fast the song at hand scrolls by itself: scripts set speeds outright, cues are times as fast */
    double scroll = 1;
    final Set<String> unknown = new LinkedHashSet<>();

    Mods(Bundle b) {
        this.b = b;
        for (String n : b.names()) index(n);
        for (String n : b.names()) {
            String low = n.toLowerCase(Locale.ROOT), id = Bundle.stem(Bundle.base(low));
            if (!low.endsWith(".lua") && !low.endsWith(".hx") && !low.endsWith(".hxc") && !low.endsWith(".hscript")) continue;
            boolean type = low.matches("(.*/)?(custom_notetypes|notetypes|notes|notekinds)/[^/]+"), event = low.matches("(.*/)?(custom_events|events)/[^/]+");
            if (type) { Kind k = script(text(n)); if (k != null) types.put(Bundle.plain(id), k); }
            if (event) { List<Cue> l = new ArrayList<>(); calls(text(n), 0, l, new Tags(text(n))); if (!l.isEmpty()) events.put(Bundle.plain(id), l); }
        }
    }
    private void index(String n) { if (Bundle.ext(n).equals("png") && !b.has(n.substring(0, n.length() - 4) + ".xml") && !b.has(n.substring(0, n.length() - 4) + ".txt")) { // sheets of many pictures are no overlays
            String low = n.toLowerCase(Locale.ROOT); int i = low.lastIndexOf("images/"); files.putIfAbsent(i >= 0 ? low.substring(i + 7, low.length() - 4) : Bundle.stem(Bundle.base(low)), n); } }
    private String text(String n) { try { return b.bytes(n).length > 2 << 20 ? "" : b.text(n); } catch (java.io.IOException e) { return ""; } }

    // ---------------------------------------------------------------- notes

    /** What a note type's script sets on its notes. */
    private static Kind script(String t) {
        String s = t.replaceAll("(?m)--.*$|//.*$", "").replaceAll("\\s+", "");
        boolean ignore = s.matches("(?s).*ignoreNote['\"]?[,=]+true.*") || s.matches("(?s).*(mustBeAvoided|avoid)['\"]?[,=]+true.*"), miss = s.matches("(?s).*hitCausesMiss['\"]?[,=]+true.*");
        double hurt = value(s, "missHealth"), heal = value(s, "hitHealth");
        boolean dies = s.matches("(?s).*(setProperty\\('health',(0|-\\d)|health=0|health=-|setHealth\\(0|instakill|gameOver).*");
        if (ignore || miss) return dies || hurt >= .9 || heal <= -.9 ? Kind.DEATH : Kind.MINE;
        if (dies || hurt >= .3) return Kind.MUST;
        if (!Double.isNaN(heal) && heal >= .1) return Kind.HEAL;
        if (!Double.isNaN(heal) && heal < 0) return Kind.MINE;
        if (s.matches("(?s).*noAnimation['\"]?[,=]+true.*")) return Kind.QUIET;
        return null;
    }
    private static double value(String s, String key) { Matcher m = Pattern.compile(key + "['\"]?[,=]+'?(-?[\\d.]+)").matcher(s); return m.find() ? Deltarune.num(m.group(1), Double.NaN) : Double.NaN; }

    Kind kind(String type) {
        if (type == null || type.isBlank() || type.equals("0") || type.equals("false") || type.equals("default") || type.equals("normal")) return Kind.NORMAL;
        Kind k = types.get(Bundle.plain(type));
        if (k != null) return k;
        String t = type.toLowerCase(Locale.ROOT);
        if (t.matches(".*(death|kill|instakill|halo|deadly).*")) return Kind.DEATH;
        if (t.matches(".*(hurt|\\bmine|poison|danger|fire note|burn|spike|trap|bomb|don'?t hit|avoid|glitch note|corrupt).*")) return Kind.MINE;
        if (t.matches(".*(warn|must|parry|dodge|attack|bullet|shoot|block|slash|punch|duel|important|caution|sword).*")) return Kind.MUST;
        if (t.matches(".*(heal|health|life|heart|potion|cure).*")) return Kind.HEAL;
        if (t.matches(".*(gold|coin|bonus|star|ring|gem|crystal|token).*")) return Kind.GOLD;
        if (t.matches(".*(revers|backward|boomerang|rewind).*")) return Kind.BACK;
        if (t.matches(".*(ghost|phantom|invisible|fade|vanish|stealth).*")) return Kind.GHOST;
        if (t.matches(".*(swap|switch lane|teleport|swerve|shift).*")) return Kind.SWAP;
        if (t.matches(".*(no anim|noanim|nosing|no sing).*")) return Kind.QUIET;
        if (t.matches("\\s*(alt|mom|hey).*|.*\\balt\\b.*|.*anim.*")) return Kind.ALT;
        return Kind.NORMAL;
    }
    /** "GF Sing", "Dad 2 Sing", "mario note": another singer on the same track. Null = the usual one. */
    static String singer(String type) {
        if (type == null) return null;
        Matcher m = Pattern.compile("(?i)^\\s*(?:(.+?)[ _-]*(?:sing|sings|singing|vocal|vocals)|(?:sing|singer)[ _:-]+(.+))\\s*(?:note|notes)?\\s*$").matcher(type);
        if (!m.matches()) return null;
        String who = m.group(1) != null ? m.group(1) : m.group(2);
        return who.toLowerCase(Locale.ROOT).matches("no|alt|both|duet|all") ? null : name(who);
    }
    /** "tricky-phase2" is Tricky Phase2, and the short names everybody uses are written out. */
    static String name(String id) {
        return switch (id.trim().toLowerCase(Locale.ROOT)) { case "" -> ""; case "bf", "boyfriend" -> "Boyfriend"; case "gf", "girlfriend" -> "Girlfriend"; case "dad" -> "Dad"; case "mom" -> "Mom"; default -> Fnf.nice(id.trim()); };
    }

    // ---------------------------------------------------------------- events

    private static String part(String who) {
        String w = who.trim().toLowerCase(Locale.ROOT);
        return w.matches("0|bf.*|boyfriend.*|player.*") ? Fnf.YOU : w.matches("1|dad.*|opponent.*|enemy.*") ? Fnf.THEM : w.matches("2|gf.*|girlfriend.*") ? Fnf.GF : "";
    }
    /** All numbers in a value: "0.5, 0.01" */
    private static double[] nums(String... v) { List<Double> l = new ArrayList<>(); for (String s : v) { Matcher m = Pattern.compile("(?<![\\w#])-?\\d*\\.?\\d+(?![\\w])").matcher(s == null ? "" : s); while (m.find()) l.add(Deltarune.num(m.group(), 0)); } return l.stream().mapToDouble(x -> x).toArray(); }
    private static double at(double[] n, int i, double d) { return i < n.length ? n[i] : d; }
    static String color(String s, String d) {
        String t = s == null ? "" : s.trim();
        Matcher m = Pattern.compile("(?i)(?:0x|#)([0-9a-f]{8}|[0-9a-f]{6})\\b|\\b([0-9a-f]{6}|[0-9a-f]{8})\\b").matcher(t);
        if (m.find()) { String c = m.group(1) != null ? m.group(1) : m.group(2); return c.substring(c.length() - 6).toUpperCase(Locale.ROOT); }
        for (String[] c : new String[][]{{"white", "FFFFFF"}, {"black", "000000"}, {"red", "FF3030"}, {"blue", "3060FF"}, {"green", "30E050"}, {"yellow", "FFE040"}, {"purple", "A040FF"}, {"pink", "FF60C0"}, {"cyan", "40E0FF"}, {"orange", "FF9030"}}) if (t.toLowerCase(Locale.ROOT).contains(c[0])) return c[1];
        if (t.matches("-?\\d{7,}")) return String.format("%06X", (int) (long) Deltarune.num(t, 0) & 0xFFFFFF);
        return d;
    }

    /** One event, by its name and values, whatever engine it's from. */
    void event(double t, String name, List<String> v, List<Cue> out) {
        String low = name.toLowerCase(Locale.ROOT).trim(), v1 = v.isEmpty() ? "" : v.get(0), v2 = v.size() > 1 ? v.get(1) : "", all = String.join(" ", v);
        double[] n = nums(v.toArray(new String[0])), n1 = nums(v1), n2 = nums(v2);
        switch (low) {
            case "", "camera follow pos", "camera movement", "focuscamera", "set gf speed", "setcamerabop", "camera modulo change", "camera bop", "sethealthicon", "bpm change", "kill henchmen", "bg freaks expression", "trigger bg ghouls", "play sound", "time signature change", "continuous bpm change", "camera position", "hud color", "camera bop speed" -> { return; }
            case "hey!", "hey" -> { String w = part(v1); for (String p : w.isEmpty() ? List.of(Fnf.YOU, Fnf.THEM) : List.of(w)) out.add(new Cue(t, "pose", p, "hey", 0, 0)); return; }
            case "change character", "change char", "changecharacter", "swap character" -> { String w = part(v1); out.add(new Cue(t, "singer", w.isEmpty() ? Fnf.THEM : w, name(v2), 0, 0)); return; }
            case "add camera zoom" -> { out.add(new Cue(t, "zoom", at(n1, 0, .015) * 4, 0)); return; }
            case "screen shake", "camera shake" -> { double d = at(n1, 0, .4), k = at(n1, 1, at(n1, 0, 0) < .05 && n1.length == 1 ? at(n1, 0, .01) : .01); if (n1.length == 1 && n2.length > 0) k = n2[n2.length - 1]; out.add(new Cue(t, "shake", clamp(d, .05, 20), clamp(k * 40, .05, 1.5))); return; }
            case "change scroll speed", "scroll speed change", "scrollspeed", "change speed" -> { double[] q = low.startsWith("scroll speed") ? nums(v.size() > 1 ? v2 : v1) : n1; out.add(new Cue(t, "speed", clamp(at(q, 0, 1), .1, 6), clamp(low.equals("scrollspeed") ? at(n2, 0, 0) : at(n2, 0, 0), 0, 30))); return; }
            case "play animation", "playanimation" -> { String w = part(v2).isEmpty() ? part(v1) : part(v2), a = part(v2).isEmpty() && !part(v1).isEmpty() ? v2 : v1; out.add(new Cue(t, "pose", w.isEmpty() ? Fnf.THEM : w, a, 0, 0)); return; }
            case "alt idle animation", "alt animation toggle" -> { String w = part(low.startsWith("alt idle") ? v1 : v.size() > 2 ? v.get(2) : "1"); boolean on = low.startsWith("alt idle") ? !v2.isBlank() : v1.equals("true"); out.add(new Cue(t, "alt", w.isEmpty() ? Fnf.THEM : w, "", on ? 1 : 0, 0)); return; }
            case "set property", "setproperty" -> { property(t, v1, v2, 0, out, null); return; }
            case "philly glow" -> { double k = at(n1, 0, 0); if (k == 2) out.add(new Cue(t, "flash", "", "FF60C0", .4, 0)); else out.add(new Cue(t, "overlay", "", "glow", 0, k > 0 ? .9 : 0)); return; }
            case "dadbattle spotlight" -> { out.add(new Cue(t, "overlay", "", "spotlight", 0, at(n1, 0, 0) > 0 ? .8 : 0)); return; }
            case "zoomcamera", "camera zoom" -> { out.add(new Cue(t, "zoomto", "", "", clamp(at(n1, 0, 1), .4, 2.5), clamp(at(n2, 0, 0), 0, 30))); return; }
            default -> { }
        }
        List<Cue> own = events.get(Bundle.plain(name));
        int before = out.size();
        boolean off = v1.trim().matches("(?i)0|off|false|end|stop|out|hide|disable|none") || low.matches(".*\\b(end|stop|off|remove|out)\\b.*");
        double sec = 0;
        for (double x : n) if (x > 0 && x <= 30) { sec = x; break; }
        String c = color(all, null);
        if (low.matches(".*(change|swap|switch|set|new|alt).*(char|singer|opponent|dad|bf|boyfriend|player|sprite|skin).*|.*(transform|morph|evolve|phase|possess|power ?up).*")) {
            String w = part(v1), who = w.isEmpty() ? v1 : v2;
            out.add(new Cue(t, "singer", w.isEmpty() ? low.matches(".*(bf|boyfriend|player).*") ? Fnf.YOU : Fnf.THEM : w, name(who.matches("[-\\d. ,]*") ? name : who), 0, 0));
        } else if (low.contains("flash")) out.add(new Cue(t, "flash", "", c == null ? "FFFFFF" : c, clamp(sec == 0 ? .5 : sec, .05, 4), 0));
        else if (low.matches(".*(shake|quake|rumble|impact).*")) out.add(new Cue(t, "shake", clamp(sec == 0 ? .5 : sec, .05, 20), clamp(at(n, 1, .01) * 40, .1, 1.5)));
        else if (low.matches(".*(vignette|static|vhs|glitch|rain|snow|blood|spotlight|sepia|gr[ae]yscale|gr[ae]y scale|heart|fire|stars|sparkle|matrix|scanline|crt|bloom|glow).*")) out.add(new Cue(t, "overlay", "", overlay(low), off ? 0 : Math.min(sec, 30), off ? 0 : .8));
        else if (low.matches(".*(letterbox|cinematic|cutscene bar|black bar|bars|widescreen).*")) out.add(new Cue(t, "overlay", "", "bars", 0, off ? 0 : at(n, 0, 1) == 0 ? 0 : 1));
        else if (low.matches(".*(fade|black ?out|blackscreen|black screen|dark|lights? out|light).*")) { boolean light = off || low.matches(".*(fade ?in|lights? on|undark).*"); out.add(new Cue(t, "fade", "", c == null ? "000000" : c, clamp(sec, 0, 10), light ? 0 : .85)); }
        else if (low.matches(".*(lyric|subtitle|caption|text|dialog|message|say).*")) { String w = v1.isBlank() ? v2 : v1; out.add(new Cue(t, "text", "", w.replaceAll("[\\r\\n]+", " "), v1.isBlank() ? 0 : clamp(at(n2, 0, 3), .3, 20), 0)); }
        else if (low.matches(".*(upside|flip|down ?scroll|invert ?(arrows|scroll|strum|notes)|reverse).*")) out.add(new Cue(t, "flip", off ? 0 : 1, 0));
        else if (low.matches(".*(swap|switch).*(strum|arrow|side|note).*|.*(strum|arrow|side)s? (swap|switch).*")) out.add(new Cue(t, "swap", off ? 0 : 1, 0));
        else if (low.matches(".*(spin|rotate|barrel).*")) out.add(new Cue(t, "spin", 1, clamp(sec == 0 ? 1 : sec, .1, 20)));
        else if (low.matches(".*(angle|tilt|lean).*")) out.add(new Cue(t, "tilt", clamp(at(n, 0, 0), -60, 60), clamp(at(n, 1, .5), 0, 10)));
        else if (low.matches(".*(wav[ey]|wobbl|drunk|wiggl|sway|shader|distort).*")) out.add(new Cue(t, "wobble", off ? 0 : 1, 0));
        else if (low.matches(".*(scroll|note) ?speed.*")) out.add(new Cue(t, "speed", clamp(at(n, 0, 1), .1, 6), clamp(at(n, 1, 0), 0, 30)));
        else if (low.contains("zoom")) { double z = at(n, 0, .06); out.add(z > .4 ? new Cue(t, "zoomto", clamp(z, .4, 2.5), clamp(at(n, 1, .5), 0, 30)) : new Cue(t, "zoom", clamp(z * 4, .02, .6), 0)); }
        else if (low.matches(".*(hide|show|toggle).*(hud|ui).*|.*(hud|ui) ?(fade|alpha|visib).*")) out.add(new Cue(t, "hud", low.contains("show") || v1.equalsIgnoreCase("true") || at(n, 0, 0) >= 1 && !low.contains("hide") ? 1 : 0, clamp(at(n, 1, .5), 0, 10)));
        else if (low.matches(".*(overlay|picture|image|jump ?scare|screamer|pop ?up|show ).*")) { String f = picture(v1); if (f == null) f = picture(v2); if (f == null) f = picture(name); if (f != null) out.add(new Cue(t, "picture", "", f, off ? 0 : clamp(sec == 0 ? 1.5 : sec, .1, 30), off ? 0 : 1)); else if (low.matches(".*(scare|scream).*")) { out.add(new Cue(t, "flash", "", "FF3030", .6, 0)); out.add(new Cue(t, "shake", .7, 1)); } }
        if (out.size() == before && own != null) for (Cue q : own) out.add(q.at(t + q.time()));
        if (out.size() == before) unknown.add(name);
    }
    private static String overlay(String s) {
        for (String[] k : new String[][]{{"vignette", "vignette"}, {"static", "static"}, {"vhs", "vhs"}, {"scanline", "vhs"}, {"crt", "vhs"}, {"glitch", "glitch"}, {"rain", "rain"}, {"snow", "snow"}, {"blood", "blood"}, {"spotlight", "spotlight"}, {"sepia", "sepia"}, {"scale", "grey"}, {"heart", "hearts"}, {"fire", "fire"}, {"star", "stars"}, {"sparkle", "stars"}, {"matrix", "vhs"}, {"glow", "glow"}, {"bloom", "glow"}}) if (s.contains(k[0])) return k[1];
        return "vignette";
    }
    private static double clamp(double v, double a, double b) { return Double.isFinite(v) ? Math.max(a, Math.min(b, v)) : a; }

    /** A picture a mod names, as a file in the bundle. */
    private String picture(String id) {
        if (id == null || id.isBlank()) return null;
        String k = id.trim().toLowerCase(Locale.ROOT).replace('\\', '/').replaceAll("\\.png$", "");
        if (files.containsKey(k)) return files.get(k);
        for (Map.Entry<String, String> e : files.entrySet()) if (Bundle.base(e.getKey()).equals(Bundle.base(k)) && k.length() > 2) return e.getValue();
        return null;
    }

    /** Things in a song's scripts that have a name: pictures, plain colours, texts. */
    private final class Tags {
        final Map<String, String> pictures = new HashMap<>(), colors = new HashMap<>();
        final Set<String> front = new java.util.HashSet<>();
        Tags(String t) {
            Matcher m = Pattern.compile("makeLuaSprite\\(\\s*['\"]([^'\"]+)['\"]\\s*,\\s*['\"]([^'\"]+)['\"]").matcher(t);
            while (m.find()) { String f = picture(m.group(2)); if (f != null) pictures.put(m.group(1), f); }
            m = Pattern.compile("makeGraphic\\(\\s*['\"]([^'\"]+)['\"]\\s*,[^,]*,[^,]*,\\s*['\"]([^'\"]+)['\"]").matcher(t);
            while (m.find()) colors.put(m.group(1), color(m.group(2), "000000"));
            // only what's stuck to the screen is an overlay; the rest is scenery
            m = Pattern.compile("setObjectCamera\\(\\s*['\"]([^'\"]+)['\"]\\s*,\\s*['\"](?:cam)?(?:hud|other)['\"]", Pattern.CASE_INSENSITIVE).matcher(t);
            while (m.find()) front.add(m.group(1));
        }
    }

    /** Setting something in the game: camera, notes, or one of the script's own pictures. */
    private void property(double t, String what, String value, double sec, List<Cue> out, Tags tags) {
        String p = what.trim(), low = p.toLowerCase(Locale.ROOT), v = value.trim();
        double n = v.equalsIgnoreCase("true") ? 1 : v.equalsIgnoreCase("false") ? 0 : at(nums(v), 0, Double.NaN);
        if (Double.isNaN(n)) return;
        sec = clamp(sec, 0, 30);
        if (low.contains("camzoom") || low.equals("camgame.zoom") || low.equals("camera.zoom")) out.add(new Cue(t, "zoomto", clamp(n, .4, 2.5), sec));
        else if (low.matches("cam(hud|era)?.*\\.(alpha|visible)") || low.equals("camhud")) { if (low.contains("game")) out.add(new Cue(t, "fade", "", "000000", sec, 1 - clamp(n, 0, 1))); else out.add(new Cue(t, "hud", clamp(n, 0, 1), sec)); }
        else if (low.matches("cam.*\\.angle") || low.matches("camera.*angle")) { if (Math.abs(n) >= 180) out.add(new Cue(t, "spin", clamp(n / 360, -8, 8), sec == 0 ? 1 : sec)); else out.add(new Cue(t, "tilt", n, sec)); }
        else if (low.equals("songspeed") || low.contains("scrollspeed")) out.add(new Cue(t, "speed", clamp(n / Math.max(.1, scroll), .1, 6), sec));
        else if (low.contains("downscroll")) out.add(new Cue(t, "flip", n > 0 ? 1 : 0, 0));
        else if (tags != null && low.matches("[^.]+(\\.(alpha|visible))?")) {
            String id = p.replaceAll("\\..*$", "");
            if (!tags.front.contains(id)) return;
            if (tags.pictures.containsKey(id)) out.add(new Cue(t, "picture", "", tags.pictures.get(id), 0, clamp(n, 0, 1)));
            else if (tags.colors.containsKey(id)) out.add(new Cue(t, "fade", "", tags.colors.get(id), sec, clamp(n, 0, 1) * .95));
        }
    }

    // ---------------------------------------------------------------- scripts

    /** Reads one of a song's scripts: what it does at which step or beat. */
    void song(String file, Song s, List<Cue> out) {
        String t = text(file).replaceAll("(?m)--(?!\\[\\[).*$|//.*$", "");
        if (t.isBlank()) return;
        Tags tags = new Tags(t);
        // "if curStep == 128 then", "case 128:", several at once with or between them
        record Mark(int from, int to, double time) {}
        List<Mark> marks = new ArrayList<>();
        Matcher m = Pattern.compile("\\b(curStep|curBeat|curDecStep|curDecBeat|curSection|getSongPosition\\(\\)|Conductor\\.songPosition|songPosition)\\s*(==|>=)\\s*(\\d+(?:\\.\\d+)?)").matcher(t);
        while (m.find()) { double v = Deltarune.num(m.group(3), 0); String k = m.group(1); marks.add(new Mark(m.start(), m.end(), k.contains("osition") ? v : time(s, k.contains("Step") ? v / 4 : k.contains("Section") ? v * 4 : v))); }
        m = Pattern.compile("\\bcase\\s+(\\d+(?:\\s*[,|]\\s*\\d+)*)\\s*:").matcher(t);
        while (m.find()) {
            String before = t.substring(0, m.start());
            int step = Math.max(before.lastIndexOf("curStep"), Math.max(before.lastIndexOf("stepHit"), before.lastIndexOf("StepHit"))), beat = Math.max(before.lastIndexOf("curBeat"), Math.max(before.lastIndexOf("beatHit"), before.lastIndexOf("BeatHit")));
            if (step < 0 && beat < 0) continue;
            for (String v : m.group(1).split("[,|]")) marks.add(new Mark(m.start(), m.end(), time(s, Deltarune.num(v.trim(), 0) / (step > beat ? 4 : 1))));
        }
        marks.sort(java.util.Comparator.comparingInt(Mark::from).thenComparingInt(Mark::to));
        for (int i = 0; i < marks.size(); i++) {
            Mark a = marks.get(i);
            // marks right behind each other share what follows
            int end = a.to, j = i + 1;
            while (j < marks.size() && (marks.get(j).from <= end || t.substring(end, marks.get(j).from).matches("(?s)[\\s()|&]*(or|and|\\|\\|)?[\\s()|&]*"))) { end = Math.max(end, marks.get(j).to); j++; }
            int stop = j < marks.size() ? marks.get(j).from : t.length();
            Matcher f = Pattern.compile("(?m)^\\s*(local\\s+)?function\\b|\\bfunction\\s+on[A-Z]").matcher(t);
            if (f.find(end) && f.start() < stop) stop = f.start();
            stop = Math.min(stop, end + 6000);
            if (a.time >= 0) calls(t.substring(end, stop), a.time, out, tags);
        }
    }
    private static double time(Song s, double beat) {
        double ms = beat * 500;
        for (int i = 0; i < 40; i++) { double off = beat - s.beatAt(ms); if (Math.abs(off) < 1e-6) break; ms += off * 60000 / Math.max(1, s.bpmAt(ms)); }
        return ms;
    }

    private static List<String> args(String s) {
        List<String> l = new ArrayList<>();
        StringBuilder o = new StringBuilder();
        char q = 0;
        int deep = 0;
        for (char c : s.toCharArray()) {
            if (q != 0) { if (c == q) q = 0; else o.append(c); continue; }
            if (c == '\'' || c == '"') { q = c; continue; }
            if (c == '(' || c == '{' || c == '[') deep++;
            if (c == ')' || c == '}' || c == ']') deep--;
            if (c == ',' && deep == 0) { l.add(o.toString().trim()); o.setLength(0); } else o.append(c);
        }
        if (!o.toString().isBlank() || !l.isEmpty()) l.add(o.toString().trim());
        return l;
    }
    private static String arg(List<String> a, int i) { return i < a.size() ? a.get(i) : ""; }

    /** The things a piece of script does, one after the other. */
    private void calls(String t, double at, List<Cue> out, Tags tags) {
        int most = out.size() + 60;
        Matcher m = Pattern.compile("([\\w.]+)\\s*\\(((?:[^()'\"]|'[^'\\n]*'|\"[^\"\\n]*\"|\\([^()]*\\))*)\\)|\\b(defaultCamZoom|songSpeed|scrollSpeed|(?:camHUD|camGame)\\.(?:alpha|zoom|angle|visible))\\s*=\\s*([\\w.-]+)").matcher(t);
        while (m.find() && out.size() < most) {
            if (m.group(3) != null) { property(at, m.group(3), m.group(4), 0, out, tags); continue; }
            String f = m.group(1), low = f.toLowerCase(Locale.ROOT);
            List<String> a = args(m.group(2));
            double sec = at(nums(arg(a, 2)), 0, .5);
            if (low.endsWith("triggerevent")) event(at, arg(a, 0), a.size() > 1 ? a.subList(1, a.size()) : List.of(), out);
            else if (low.equals("cameraflash")) out.add(new Cue(at, "flash", "", color(arg(a, 1), "FFFFFF"), clamp(sec, .05, 4), 0));
            else if (low.equals("camerashake")) out.add(new Cue(at, "shake", clamp(sec, .05, 20), clamp(at(nums(arg(a, 1)), 0, .01) * 40, .05, 1.5)));
            else if (low.equals("camerafade")) out.add(new Cue(at, "fade", "", color(arg(a, 1), "000000"), clamp(sec, 0, 10), arg(a, 4).equals("true") ? 0 : .95));
            else if (low.endsWith(".flash")) out.add(new Cue(at, "flash", "", color(arg(a, 0), "FFFFFF"), clamp(at(nums(arg(a, 1)), 0, .5), .05, 4), 0));
            else if (low.endsWith(".shake")) out.add(new Cue(at, "shake", clamp(at(nums(arg(a, 1)), 0, .5), .05, 20), clamp(at(nums(arg(a, 0)), 0, .01) * 40, .05, 1.5)));
            else if (low.endsWith(".fade")) out.add(new Cue(at, "fade", "", color(arg(a, 0), "000000"), clamp(at(nums(arg(a, 1)), 0, 1), 0, 10), arg(a, 2).equals("true") ? 0 : .95));
            else if (low.equals("setproperty") || low.equals("setpropertyfromclass")) property(at, arg(a, a.size() - 2 < 0 ? 0 : a.size() - 2), arg(a, a.size() - 1), 0, out, tags);
            else if (low.equals("dotweenzoom")) property(at, "defaultCamZoom", arg(a, 2), at(nums(arg(a, 3)), 0, .5), out, tags);
            else if (low.equals("dotweenalpha")) property(at, arg(a, 1).startsWith("cam") ? arg(a, 1) + ".alpha" : arg(a, 1), arg(a, 2), at(nums(arg(a, 3)), 0, .5), out, tags);
            else if (low.equals("dotweenangle") && arg(a, 1).startsWith("cam")) property(at, arg(a, 1) + ".angle", arg(a, 2), at(nums(arg(a, 3)), 0, .5), out, tags);
            else if (low.equals("notetweenangle") && Math.abs(at(nums(arg(a, 2)), 0, 0)) >= 180) { if (out.isEmpty() || !out.get(out.size() - 1).type().equals("spin") || out.get(out.size() - 1).time() != at) out.add(new Cue(at, "spin", 1, clamp(at(nums(arg(a, 3)), 0, 1), .1, 20))); }
            else if (low.equals("characterplayanim") || low.equals("playanim") && a.size() > 1 || low.equals("objectplayanimation")) { if (!part(arg(a, 0)).isEmpty()) out.add(new Cue(at, "pose", part(arg(a, 0)), arg(a, 1), 0, 0)); }
            else if (low.endsWith("changecharacter") || low.equals("switchcharacter")) event(at, "Change Character", a, out);
            else if (low.equals("settextstring")) out.add(new Cue(at, "text", "", arg(a, 1), 4, 0));
            else if (low.equals("addluasprite") && tags.front.contains(arg(a, 0))) property(at, arg(a, 0), "1", 0, out, tags);
            else if (low.equals("removeluasprite") && tags.front.contains(arg(a, 0))) property(at, arg(a, 0), "0", 0, out, tags);
            else if (low.equals("startvideo") || low.equals("playvideo")) unknown.add("video");
        }
    }

    // ---------------------------------------------------------------- putting it together

    /** Values of an event as text, whatever shape they have. */
    static List<String> values(JsonElement v) {
        List<String> l = new ArrayList<>();
        if (v == null || v.isJsonNull()) return l;
        if (v.isJsonArray()) { for (JsonElement e : v.getAsJsonArray()) l.add(e.isJsonPrimitive() ? e.getAsString() : e.isJsonNull() ? "" : e.toString()); }
        else if (v.isJsonObject()) for (Map.Entry<String, JsonElement> e : v.getAsJsonObject().entrySet()) { if (e.getValue().isJsonPrimitive()) l.add(e.getValue().getAsString()); }
        else l.add(v.getAsString());
        return l;
    }

    /** The events of the current base game: their values have names. */
    void base(double t, String name, JsonElement v, double step, List<Cue> out) {
        JsonObject o = J.obj(v);
        switch (name) {
            case "ZoomCamera" -> out.add(new Cue(t, "zoomto", clamp(J.num(o, "zoom", 1), .4, 2.5), J.str(o, "ease", "").equals("INSTANT") ? 0 : clamp(J.num(o, "duration", 4) * step / 1000, 0, 30)));
            case "ScrollSpeed" -> out.add(new Cue(t, "speed", clamp(J.num(o, "scroll", 1), .1, 6), clamp(J.num(o, "duration", 4) * step / 1000, 0, 30)));
            case "PlayAnimation" -> event(t, "Play Animation", List.of(J.str(o, "anim", ""), J.str(o, "target", "")), out);
            default -> event(t, name, values(v), out);
        }
    }

    /** Psych and older engines: [[time, [[name, value1, value2], ...]], ...] */
    void psych(JsonArray l, List<Cue> out) {
        for (JsonElement e : l) {
            if (!e.isJsonArray() || e.getAsJsonArray().size() < 2 || !e.getAsJsonArray().get(1).isJsonArray()) continue;
            double t = J.num(e.getAsJsonArray(), 0, 0);
            for (JsonElement x : e.getAsJsonArray().get(1).getAsJsonArray()) if (x.isJsonArray()) { List<String> v = values(x); if (!v.isEmpty()) event(t, v.get(0), v.subList(1, v.size()), out); }
        }
    }

    /** Leaves the same thing at the same time in only once, and scroll speeds are measured against the chart's own where they're the engine's absolute ones. */
    static void finish(Song s, List<Cue> l) {
        Set<String> have = new LinkedHashSet<>();
        for (Cue c : s.cues) have.add(key(c));
        for (Cue c : l) if (Double.isFinite(c.time()) && have.add(key(c))) s.cues.add(c);
    }
    private static String key(Cue c) { return Math.round(c.time() / 20) + c.type() + c.who() + c.text() + Math.round(c.a() * 100); }

    /** Pictures the cues ended up using. */
    static void pictures(Song s) { Set<String> l = new LinkedHashSet<>(); for (Cue c : s.cues) if (c.type().equals("picture")) l.add(c.text()); s.pictures.clear(); s.pictures.addAll(l); }
}
