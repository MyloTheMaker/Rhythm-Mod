package dev.rhythmmod.song.imports;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import java.io.StringReader;

/** Forgiving JSON: charts in the wild miss fields, end in junk, or write numbers as text. */
final class J {
    static JsonObject parse(String s) {
        int end = s.lastIndexOf('}');
        if (end >= 0) s = s.substring(0, end + 1);
        JsonReader r = new JsonReader(new StringReader(s));
        r.setLenient(true);
        JsonElement e;
        try { e = JsonParser.parseReader(r); } catch (com.google.gson.JsonParseException x) { return loose(s); }
        if (!e.isJsonObject()) throw new IllegalArgumentException("not a chart");
        return e.getAsJsonObject();
    }
    /** For files with commas missing or to spare. */
    static JsonObject loose(String s) {
        JsonElement e = Loose.parse(s);
        if (!e.isJsonObject()) throw new IllegalArgumentException("not a chart");
        return e.getAsJsonObject();
    }
    static JsonObject obj(JsonElement e) { return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject(); }
    static JsonObject obj(JsonObject o, String k) { return obj(o.get(k)); }
    static JsonArray arr(JsonObject o, String k) { JsonElement e = o.get(k); return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray(); }
    static double num(JsonElement e, double d) { try { return e == null || !e.isJsonPrimitive() ? d : e.getAsJsonPrimitive().isBoolean() ? (e.getAsBoolean() ? 1 : 0) : e.getAsDouble(); } catch (NumberFormatException x) { return d; } }
    static double num(JsonObject o, String k, double d) { return num(o.get(k), d); }
    static double num(JsonArray a, int i, double d) { return i < a.size() ? num(a.get(i), d) : d; }
    static String str(JsonObject o, String k, String d) { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() && !e.getAsString().isBlank() ? e.getAsString() : d; }
    static boolean yes(JsonObject o, String k) { return num(o, k, 0) != 0 || "true".equals(str(o, k, "")); }
    private J() {}
}
