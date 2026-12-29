package dev.rhythmmod.song.imports;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Reads JSON the way games that write it by hand do: commas may be missing, doubled or left over, text may run over several lines, comments are
 * skipped, and a file that stops in the middle still gives everything up to there. A Dance of Fire and Ice saves its levels like that.
 */
final class Loose {
    private final String s;
    private int i, deep;
    private Loose(String s) { this.s = s; }

    static JsonElement parse(String s) {
        Loose l = new Loose(s);
        l.skip();
        if (l.i >= s.length()) throw new IllegalArgumentException("the file is empty");
        return l.value();
    }

    /** Spaces, commas and comments. */
    private void skip() {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c <= ' ' || c == ',' || c == '\uFEFF' || c == '\u00A0') i++;
            else if (s.startsWith("//", i)) { int e = s.indexOf('\n', i); i = e < 0 ? s.length() : e; }
            else if (s.startsWith("/*", i)) { int e = s.indexOf("*/", i + 2); i = e < 0 ? s.length() : e + 2; }
            else return;
        }
    }
    private JsonElement value() {
        if (i >= s.length()) return JsonNull.INSTANCE;
        char c = s.charAt(i);
        if (c == '{' || c == '[') {
            if (++deep > 200) throw new IllegalArgumentException("not a chart");
            JsonElement e = c == '{' ? object() : array();
            deep--;
            return e;
        }
        if (c == '"' || c == '\'') return new JsonPrimitive(string());
        int from = i;
        while (i < s.length() && ",:{}[]\"\n\r\t ".indexOf(s.charAt(i)) < 0) i++;
        if (i == from) { i++; return JsonNull.INSTANCE; } // something that has no business here
        String w = s.substring(from, i);
        switch (w) { case "true", "True" -> { return new JsonPrimitive(true); } case "false", "False" -> { return new JsonPrimitive(false); } case "null" -> { return JsonNull.INSTANCE; } default -> { } }
        try {
            if (w.matches("-?\\d{1,18}")) return new JsonPrimitive(Long.parseLong(w));
            double d = Double.parseDouble(w);
            if (Double.isFinite(d)) return new JsonPrimitive(d);
        } catch (NumberFormatException e) { /* a word */ }
        return new JsonPrimitive(w);
    }
    private JsonObject object() {
        JsonObject o = new JsonObject();
        i++;
        while (true) {
            skip();
            if (i >= s.length()) return o;
            char c = s.charAt(i);
            if (c == '}') { i++; return o; }
            if (c == ']') return o; // the end of this one was forgotten
            String k;
            if (c == '"' || c == '\'') k = string();
            else { int from = i; while (i < s.length() && ":,{}[]\"\n".indexOf(s.charAt(i)) < 0) i++; if (i == from) { i++; continue; } k = s.substring(from, i).trim(); }
            skip();
            if (i >= s.length() || s.charAt(i) != ':') continue;
            i++;
            int at = i;
            while (i < s.length() && s.charAt(i) <= ' ') i++;
            if (i < s.length() && (s.charAt(i) == ',' || s.charAt(i) == '}')) { o.add(k, JsonNull.INSTANCE); continue; } // nothing after the colon
            i = at;
            skip();
            o.add(k, value());
        }
    }
    private JsonArray array() {
        JsonArray a = new JsonArray();
        i++;
        while (true) {
            skip();
            if (i >= s.length()) return a;
            char c = s.charAt(i);
            if (c == ']') { i++; return a; }
            if (c == '}') { return a; }
            if (c == ':') { i++; continue; }
            a.add(value());
        }
    }
    private String string() {
        char q = s.charAt(i++);
        StringBuilder b = null;
        int from = i;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == q) { String r = b == null ? s.substring(from, i) : b.append(s, from, i).toString(); i++; return r; }
            if (c != '\\' || i + 1 >= s.length()) { i++; continue; }
            if (b == null) b = new StringBuilder();
            b.append(s, from, i);
            char e = s.charAt(i + 1);
            i += 2;
            switch (e) {
                case 'n' -> b.append('\n'); case 't' -> b.append('\t'); case 'r' -> b.append('\r'); case 'b' -> b.append('\b'); case 'f' -> b.append('\f');
                case 'u' -> { try { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; } catch (RuntimeException x) { b.append('u'); } }
                default -> b.append(e);
            }
            from = i;
        }
        return b == null ? s.substring(from) : b.append(s, from, s.length()).toString();
    }
}
