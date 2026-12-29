package dev.rhythmmod.song;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What's said around a song in a week. It lives in dialogue.txt beside the song, so anybody can write one:
 * <pre>
 * Vee: Is this thing on?
 * You [happy]: Loud and clear!
 * A line without a name is the narrator.
 * == after the song ==
 * Vee: Not bad.
 * @face Vee = vee.png
 * @face Vee [angry] = vee_angry.png
 * @right Pico
 * </pre>
 */
public final class Talk {
    public static final String FILE = "dialogue.txt";
    /** who = "" for the narrator */
    public record Line(String who, String mood, String text) {}
    public final List<Line> before = new ArrayList<>(), after = new ArrayList<>();
    /** "Vee" or "Vee [angry]" and the picture in the song's folder */
    public final Map<String, String> faces = new LinkedHashMap<>();
    /** who stands on the right, besides you */
    public final Set<String> right = new LinkedHashSet<>();

    private static final Pattern SAID = Pattern.compile("([\\p{L}\\p{N}?!][^:\\[\\]=]{0,30}?)\\s*(?:\\[([^\\]]{1,30})\\])?\\s*:(?:\\s+(.*)|)"), FACE = Pattern.compile("@face\\s+([^=]+?)\\s*=\\s*(\\S+)"), PART = Pattern.compile("=+\\s*(before|after)\\b.*", Pattern.CASE_INSENSITIVE);
    private static final int MOST = 500;

    public boolean isEmpty() { return before.isEmpty() && after.isEmpty(); }
    public static boolean you(String who) { return who.toLowerCase(Locale.ROOT).matches("you|player|bf|boyfriend"); }
    public boolean onRight(String who) { return you(who) || right.stream().anyMatch(who::equalsIgnoreCase); }
    /** The picture for a line, or null. */
    public String face(Line l) {
        String plain = null;
        for (Map.Entry<String, String> e : faces.entrySet()) { if (e.getKey().equalsIgnoreCase(l.who + " [" + l.mood + "]")) return e.getValue(); if (e.getKey().equalsIgnoreCase(l.who)) plain = e.getValue(); }
        return plain;
    }

    public static Talk parse(String text) {
        Talk t = new Talk();
        List<Line> to = t.before;
        for (String s : text.replace("\uFEFF", "").split("\\R")) {
            s = s.strip();
            if (s.isEmpty() || s.startsWith("#")) continue;
            Matcher m = PART.matcher(s);
            if (m.matches()) { to = m.group(1).equalsIgnoreCase("after") ? t.after : t.before; continue; }
            m = FACE.matcher(s);
            if (m.matches()) { if (m.group(2).matches("[A-Za-z0-9_][A-Za-z0-9_.-]{0,80}") && t.faces.size() < 200) t.faces.put(m.group(1).replaceAll("\\s*\\[\\s*", " [").replaceAll("\\s*\\]", "]"), m.group(2)); continue; }
            if (s.startsWith("@right ")) { t.right.add(s.substring(7).strip()); continue; }
            if (s.startsWith("@") || to.size() >= MOST) continue;
            m = SAID.matcher(s);
            Line l = s.startsWith(":") ? new Line("", "", cut(s.substring(1))) : m.matches() ? new Line(m.group(1).strip(), m.group(2) == null ? "" : m.group(2).strip(), cut(m.group(3) == null ? "" : m.group(3))) : new Line("", "", cut(s));
            if (!l.text.isEmpty()) to.add(l);
        }
        return t;
    }
    private static String cut(String s) { s = s.replaceAll("[\\p{Cntrl}\u00A7]+", " ").strip(); return s.length() > 600 ? s.substring(0, 600) : s; }
    /** A name that can stand in front of a colon. */
    public static String name(String s) { s = s.replaceAll("[:\\[\\]=\\p{Cntrl}]", " ").replaceAll("\\s+", " ").replaceFirst("^[^\\p{L}\\p{N}?!]+", "").strip(); return s.length() > 30 ? s.substring(0, 30).strip() : s; }

    public String text() {
        StringBuilder o = new StringBuilder();
        for (Line l : before) o.append(line(l)).append('\n');
        if (!after.isEmpty()) { o.append("\n== after the song ==\n"); for (Line l : after) o.append(line(l)).append('\n'); }
        if (!faces.isEmpty() || !right.isEmpty()) o.append('\n');
        for (String r : right) o.append("@right ").append(r).append('\n');
        faces.forEach((k, v) -> o.append("@face ").append(k).append(" = ").append(v).append('\n'));
        return o.toString();
    }
    private static String line(Line l) {
        String t = cut(l.text);
        if (l.who.isEmpty()) return (SAID.matcher(t).matches() || t.matches("[#@=:].*") ? ": " : "") + t;
        return l.who + (l.mood.isEmpty() ? "" : " [" + l.mood + "]") + ": " + t;
    }
}
