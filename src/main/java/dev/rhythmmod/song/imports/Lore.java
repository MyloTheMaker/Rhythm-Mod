package dev.rhythmmod.song.imports;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.rhythmmod.song.Talk;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The story in FNF mods. Psych: data/song/dialogue.json with images/dialogue/NAME.json; older engines: ":bf:text" in dialogue.txt or songDialogue.txt;
 * the current base game: data/dialogue/conversations and speakers; Codename: dialogue.xml beside the song. Portraits come out of their sheets.
 */
final class Lore {
    private static final Pattern STARTS = Pattern.compile("(?:startDialogue|startConversation|startVideoDialogue|Conversation\\.fetch|ConversationRegistry\\.instance\\.fetchEntry)\\s*\\(\\s*['\"]([^'\"]+)['\"]"), ENDS = Pattern.compile("(?i)function\\s+(onEndSong|endSong|onSongEnd|onSongEndNext)\\b"), FUNCTION = Pattern.compile("(?m)^\\s*(?:override\\s+|public\\s+|local\\s+)*function\\b"),
        LATE = Pattern.compile("(?i)(^|[-_ .])(end|ending|post|after|outro)([-_ .\\d]|$)|(dialogue|dialog|conversation)(end|ending|post|after|outro)|(end|ending|post|after|outro)(dialogue|dialog)");
    private record Said(String id, String mood, String text) {}

    static boolean maybe(String low) { return low.matches("(.*/)?[^/]*(dialogue|dialog)[^/]*\\.(txt|json|xml)"); }

    /** files = what lies with the song, scripts included */
    static void read(Bundle b, Draft d, List<String> files, String folder, List<String> problems) {
        String title = Bundle.plain(d.song.title), first = null, last = null;
        List<String> found = new ArrayList<>(files.stream().filter(n -> maybe(n.toLowerCase(Locale.ROOT))).toList());
        for (String n : b.names()) {
            if (!n.toLowerCase(Locale.ROOT).matches("(.*/)?dialogue/conversations/[^/]+\\.json")) continue;
            String id = Bundle.plain(LATE.matcher(Bundle.stem(Bundle.base(n))).replaceAll(""));
            if (id.equals(title) || !folder.isEmpty() && id.equals(folder)) found.add(n);
        }
        // a script says best which one is when
        for (String n : files) if (n.matches("(?i).*\\.(lua|hx|hxc|hscript)")) try {
            byte[] raw = b.bytes(n);
            if (raw.length > 2 << 20) continue;
            String t = b.text(n);
            for (Matcher m = STARTS.matcher(t); m.find(); ) {
                String f = named(b, found, m.group(1));
                if (f == null) continue;
                int in = 0;
                for (Matcher q = FUNCTION.matcher(t); q.find() && q.start() < m.start(); ) in = q.start();
                Matcher e = ENDS.matcher(t.substring(in, m.start()));
                if (e.find()) { if (last == null) last = f; } else if (first == null) first = f;
            }
        } catch (IOException ignored) {}
        found.sort(java.util.Comparator.comparingInt((String n) -> rank(n)).thenComparingInt(String::length));
        for (String n : found) { boolean late = LATE.matcher(Bundle.stem(Bundle.base(n))).find(); if (late && last == null) last = n; if (!late && first == null && !n.equals(last)) first = n; }
        if (first == null && last == null) return;
        Talk t = new Talk();
        Map<String, String> names = new HashMap<>();
        String a = first, z = last;
        if (a != null) Importer.attempt(a, problems, () -> fill(b, d, said(b, a), t, t.before, names));
        if (z != null) Importer.attempt(z, problems, () -> fill(b, d, said(b, z), t, t.after, names));
        if (t.isEmpty()) return;
        d.talk = t;
        d.notes.add(d.song.title + ": found its story, " + (t.before.size() + t.after.size()) + " lines" + (d.faces.isEmpty() ? "" : " and " + d.faces.size() + " portraits"));
    }
    private static int rank(String n) { String s = Bundle.stem(Bundle.base(n)).toLowerCase(Locale.ROOT); return (Bundle.ext(n).equals("json") ? 0 : Bundle.ext(n).equals("xml") ? 1 : 2) + (s.matches(".*[-_](pt|br|ptbr|pt[-_]br|es|fr|de|it|ru|jp|ja|ko|kr|zh|cn|pl|tr|id|vi|la|esp|spanish|portuguese|russian)") ? 10 : 0); }
    private static String named(Bundle b, List<String> found, String id) {
        String p = Bundle.plain(Bundle.base(id).replaceFirst("(?i)\\.(json|txt|xml)$", ""));
        for (String n : found) if (Bundle.plain(Bundle.stem(Bundle.base(n))).equals(p)) return n;
        for (String n : b.names()) if (n.toLowerCase(Locale.ROOT).matches("(.*/)?dialogue/conversations/[^/]+\\.json") && Bundle.plain(Bundle.stem(Bundle.base(n))).equals(p)) return n;
        return null;
    }

    // ---------------------------------------------------------------- the words

    private static List<Said> said(Bundle b, String n) throws IOException {
        List<Said> l = new ArrayList<>();
        String t = b.text(n);
        if (Bundle.ext(n).equals("json")) {
            for (JsonElement e : J.arr(J.parse(t), "dialogue")) {
                JsonObject o = J.obj(e);
                String who = J.str(o, "speaker", J.str(o, "portrait", J.str(o, "char", J.str(o, "character", "")))), mood = J.str(o, "speakerAnimation", J.str(o, "expression", J.str(o, "anim", "")));
                JsonElement x = o.get("text");
                if (x != null && x.isJsonArray()) { StringBuilder s = new StringBuilder(); for (JsonElement q : x.getAsJsonArray()) if (q.isJsonPrimitive()) s.append(q.getAsString()); l.add(new Said(who, mood, s.toString())); } // one box, typed bit by bit
                else l.add(new Said(who, mood, J.str(o, "text", "")));
            }
        } else if (Bundle.ext(n).equals("xml")) {
            for (Matcher m = Pattern.compile("<line\\b([^>]*?)(?:/>|>(.*?)</line>)", Pattern.DOTALL).matcher(t); m.find(); ) {
                Map<String, String> a = attributes(m.group(1));
                String x = a.getOrDefault("text", m.group(2) == null ? "" : m.group(2).replaceAll("<!\\[CDATA\\[|\\]\\]>", ""));
                l.add(new Said(a.getOrDefault("char", a.getOrDefault("character", "")), a.getOrDefault("anim", a.getOrDefault("animation", a.getOrDefault("expression", ""))), plain(x)));
            }
        } else {
            Pattern p = Pattern.compile("^\\s*:([^:]{0,40}):(.*)$");
            String who = "";
            for (String s : t.split("\\R")) {
                if (s.isBlank()) continue;
                Matcher m = p.matcher(s);
                if (m.matches()) { who = m.group(1).trim(); s = m.group(2); }
                l.add(new Said(who, "", s));
            }
        }
        l.removeIf(s -> s.text.isBlank());
        return l.size() > 500 ? l.subList(0, 500) : l;
    }
    private static String plain(String s) { return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&#xA;", " ").replace("&amp;", "&"); }
    private static Map<String, String> attributes(String s) { Map<String, String> m = new HashMap<>(); for (Matcher q = Pattern.compile("([\\w:.-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')").matcher(s); q.find(); ) m.put(q.group(1).toLowerCase(Locale.ROOT), plain(q.group(2) != null ? q.group(2) : q.group(3))); return m; }

    private static void fill(Bundle b, Draft d, List<Said> said, Talk t, List<Talk.Line> to, Map<String, String> names) {
        String you = "", them = "";
        for (var c : d.song.charts.values()) { if (c.parts.containsKey(Fnf.YOU)) you = c.parts.get(Fnf.YOU).name; if (c.parts.containsKey(Fnf.THEM)) them = c.parts.get(Fnf.THEM).name; break; }
        for (Said s : said) {
            String id = s.id.trim(), low = id.toLowerCase(Locale.ROOT);
            String foe = them;
            String who = names.computeIfAbsent(low, k -> { JsonObject o = json(b, "speakers", id); String n = o == null ? "" : J.str(o, "name", ""); return Talk.name(!n.isBlank() ? n : k.equals("dad") && !foe.isBlank() && !foe.equals("Opponent") ? foe : Mods.name(id)); });
            if (!who.isEmpty() && !Talk.you(who) && who.equalsIgnoreCase(you)) t.right.add(who);
            String mood = Talk.name(s.mood);
            to.add(new Talk.Line(who, mood, s.text.replace("\\n", " ").replaceAll("\\s+", " ").strip()));
            if (who.isEmpty()) continue;
            String key = mood.isEmpty() ? who : who + " [" + mood + "]";
            if (t.faces.containsKey(key) || d.faces.size() >= 40) continue;
            try {
                Cut c = find(b, id, s.mood);
                if (c == null) continue;
                String at = c.toString(), f = CUTS.get().get(at);
                if (f == null || !d.faces.containsKey(f)) { byte[] png = cut(b, c); if (png == null) continue; f = "face" + d.faces.size() + ".png"; d.faces.put(f, png); CUTS.get().put(at, f); }
                t.faces.put(key, f);
                t.faces.putIfAbsent(who, f);
            } catch (IOException | RuntimeException | LinkageError e) { /* no picture, still a story */ }
        }
        CUTS.remove();
    }
    private static final ThreadLocal<Map<String, String>> CUTS = ThreadLocal.withInitial(HashMap::new);

    // ---------------------------------------------------------------- the faces

    /** where on a picture; at = null for all of it */
    private record Cut(String file, Rectangle at, boolean turned) {}

    /** dialogue/NAME.json (Psych) or dialogue/speakers/NAME.json (base game) */
    private static JsonObject json(Bundle b, String kind, String id) {
        String want = "/dialogue/" + (kind.isEmpty() ? "" : kind + "/") + id.toLowerCase(Locale.ROOT) + ".json";
        for (String n : b.names()) if (("/" + n.toLowerCase(Locale.ROOT)).endsWith(want)) try { return J.parse(b.text(n)); } catch (IOException | RuntimeException e) { return null; }
        return null;
    }
    private static Cut find(Bundle b, String id, String mood) throws IOException {
        JsonObject o = json(b, "speakers", id);
        String image = o == null ? null : J.str(o, "assetPath", null), prefix = null;
        if (o != null) prefix = prefix(o, "name", "prefix", mood);
        if (image == null && (o = json(b, "", id)) != null) { image = "dialogue/" + J.str(o, "image", id); prefix = prefix(o, "anim", "loop_name", mood); }
        String png = null;
        if (image != null) { String want = "/" + image.replaceFirst("^[^:/]+:", "").toLowerCase(Locale.ROOT) + ".png"; for (String n : b.names()) if (("/" + n.toLowerCase(Locale.ROOT)).endsWith(want)) { png = n; break; } }
        if (png == null) { // anything that looks like a portrait of them
            String who = Bundle.plain(id), full = who.equals("bf") ? "boyfriend" : who.equals("gf") ? "girlfriend" : who, m = Bundle.plain(mood);
            int best = 0;
            if (who.isEmpty()) return null;
            for (String n : b.names()) {
                String low = n.toLowerCase(Locale.ROOT);
                if (!low.endsWith(".png") || !low.contains("portrait") && !low.contains("dialog") || low.matches(".*(box|bubble|hand_textbox)[^/]*")) continue;
                String s = Bundle.plain(Bundle.stem(Bundle.base(n)));
                int k = s.equals(who) || s.equals(full) ? 6 : s.startsWith(who) || s.startsWith(full) ? 4 : who.length() > 2 && s.contains(who) ? 2 : 0;
                if (k > 0 && !m.isEmpty() && s.contains(m)) k += 3;
                if (k > 0 && low.contains("portrait")) k++;
                if (k > best) { best = k; png = n; }
            }
        }
        if (png == null) return null;
        String xml = png.substring(0, png.length() - 4) + ".xml";
        if (!b.has(xml)) return new Cut(png, null, false);
        Cut first = null, moody = null;
        String m = Bundle.plain(mood);
        for (Matcher q = Pattern.compile("<SubTexture\\b([^>]*)>").matcher(b.text(xml)); q.find(); ) {
            Map<String, String> a = attributes(q.group(1));
            String n = a.getOrDefault("name", "");
            Cut c = new Cut(png, new Rectangle((int) Deltarune.num(a.get("x"), 0), (int) Deltarune.num(a.get("y"), 0), (int) Deltarune.num(a.get("width"), 0), (int) Deltarune.num(a.get("height"), 0)), "true".equals(a.get("rotated")));
            if (c.at.width < 4 || c.at.height < 4) continue;
            if (prefix != null && n.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) return c;
            if (first == null) first = c;
            if (moody == null && !m.isEmpty() && Bundle.plain(n).contains(m)) moody = c;
        }
        return moody != null ? moody : first;
    }
    private static String prefix(JsonObject o, String key, String value, String mood) {
        String any = null;
        for (JsonElement e : J.arr(o, "animations")) { JsonObject a = J.obj(e); String p = J.str(a, value, null); if (p == null) continue; if (any == null) any = p; if (J.str(a, key, "").equalsIgnoreCase(mood)) return p; }
        return any;
    }
    /** That bit of the picture as a PNG no bigger than 512. */
    private static byte[] cut(Bundle b, Cut c) throws IOException {
        BufferedImage i;
        try (var in = javax.imageio.ImageIO.createImageInputStream(new ByteArrayInputStream(b.bytes(c.file)))) {
            var rs = javax.imageio.ImageIO.getImageReaders(in);
            if (!rs.hasNext()) return null;
            var r = rs.next();
            try {
                r.setInput(in);
                Rectangle all = new Rectangle(0, 0, r.getWidth(0), r.getHeight(0)), at = c.at == null ? all : all.intersection(c.at);
                if (at.width < 4 || at.height < 4 || (long) at.width * at.height > 40_000_000L) return null;
                var p = r.getDefaultReadParam();
                p.setSourceRegion(at);
                i = r.read(0, p);
            } finally { r.dispose(); }
        }
        int w = c.turned ? i.getHeight() : i.getWidth(), h = c.turned ? i.getWidth() : i.getHeight();
        double f = Math.min(1, 512.0 / Math.max(w, h));
        BufferedImage o = new BufferedImage(Math.max(1, (int) (w * f)), Math.max(1, (int) (h * f)), BufferedImage.TYPE_INT_ARGB);
        var g = o.createGraphics();
        if (f < 1) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.scale(f, f);
        if (c.turned) { g.translate(0, h); g.rotate(-Math.PI / 2); }
        g.drawImage(i, 0, 0, null);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(o, "png", out);
        return out.toByteArray();
    }
    private Lore() {}
}
