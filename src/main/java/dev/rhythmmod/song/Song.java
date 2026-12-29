package dev.rhythmmod.song;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A song the way the mod keeps it, whatever it was imported from. Times are in ms. */
public final class Song {
    /** An audio file. part = whose playing it is (quiet when they miss), null = the backing track. */
    public static final class Stem {
        public String file, part;
        public Stem(String file, String part) { this.file = file; this.part = part; }
    }

    public String id = "", title = "Untitled", artist = "", source = "";
    /** the week, mod or collection it came with, and its place in there */
    public String pack = "";
    public int order;
    public double length;
    /** time, beats per minute */
    public final List<double[]> timing = new ArrayList<>();
    /** time, text */
    public final List<Object[]> lyrics = new ArrayList<>();
    /** time, whose turn: 0 = side A, 1 = side B */
    public final List<double[]> focus = new ArrayList<>();
    public final LinkedHashMap<String, Chart> charts = new LinkedHashMap<>();
    public final List<Stem> stems = new ArrayList<>();
    /** what happens besides the notes */
    public final List<Cue> cues = new ArrayList<>();
    /** pictures that cues show: name in the song's folder. Kept on this computer, never sent on */
    public final List<String> pictures = new ArrayList<>();
    /** where a preview starts (ms), -1 = work it out */
    public double preview = -1;
    /** the level it came from lies beside it, with everything it looked like (level.json) */
    public boolean scene;
    public final List<SynthTrack> synth = new ArrayList<>();

    public double bpmAt(double ms) {
        double b = timing.isEmpty() ? 120 : timing.get(0)[1];
        for (double[] t : timing) { if (t[0] > ms) break; b = t[1]; }
        return b;
    }

    /** How many beats in. Before the first tempo mark it counts backwards from it. */
    public double beatAt(double ms) {
        if (timing.isEmpty()) return ms * 120 / 60000;
        double beat = 0;
        for (int i = 0; i < timing.size(); i++) {
            double[] t = timing.get(i);
            double end = i + 1 < timing.size() ? timing.get(i + 1)[0] : Double.MAX_VALUE;
            if (ms < end) return beat + (ms - t[0]) * t[1] / 60000;
            beat += (end - t[0]) * t[1] / 60000;
        }
        return beat;
    }

    public int focusAt(double ms) {
        int side = -1;
        for (double[] f : focus) { if (f[0] > ms) break; side = (int) f[1]; }
        return side;
    }

    /** Where to start when somebody only wants to hear a bit: what the song says, or its busiest quarter of a minute. */
    public double previewAt() {
        if (preview >= 0 && preview < length - 3000) return preview;
        for (Cue c : cues) if (c.type().equals("kiai") && c.a() > 0) return Math.max(0, c.time());
        List<Double> at = new ArrayList<>();
        for (Chart c : charts.values()) for (Part p : c.parts.values()) for (Note n : p.notes) at.add(n.time());
        at.sort(null);
        double best = Math.max(0, length * .3);
        int most = -1;
        for (int i = 0, j = 0; i < at.size(); i++) {
            while (j < at.size() && at.get(j) < at.get(i) + 15000) j++;
            if (at.get(i) < length * .15 || at.get(i) > length * .75) continue;
            if (j - i > most * 1.05) { most = j - i; best = at.get(i); }
        }
        return Math.max(0, best - 200);
    }

    public String lyricAt(double ms) {
        String s = "";
        for (Object[] l : lyrics) { if ((double) l[0] > ms) break; s = (String) l[1]; }
        return s;
    }

    /** Sorts everything, throws out what can't be played and works out how long it is. False = nothing left. */
    public boolean tidy() {
        timing.removeIf(t -> !(t[1] > 1 && t[1] < 5000) || Double.isNaN(t[0]));
        timing.sort(java.util.Comparator.comparingDouble(t -> t[0]));
        if (timing.isEmpty()) timing.add(new double[]{0, 120});
        lyrics.sort(java.util.Comparator.comparingDouble(l -> (double) l[0]));
        focus.sort(java.util.Comparator.comparingDouble(f -> f[0]));
        cues.removeIf(c -> c == null || !Double.isFinite(c.time()) || !Double.isFinite(c.a()) || !Double.isFinite(c.b()) || c.type() == null || c.who() == null || c.text() == null);
        cues.sort(java.util.Comparator.comparingDouble(Cue::time));
        if (cues.size() > 6000) cues.subList(6000, cues.size()).clear();
        double end = 0;
        for (Chart c : charts.values()) {
            c.parts.values().forEach(Part::tidy);
            c.parts.values().removeIf(p -> p.notes.isEmpty());
            for (Part p : c.parts.values()) for (Note n : p.notes) end = Math.max(end, n.end());
        }
        charts.values().removeIf(c -> c.parts.isEmpty());
        for (SynthTrack t : synth) for (double[] n : t.notes) end = Math.max(end, n[0] + n[1]);
        length = Math.max(length, end + 1500);
        if (title == null || title.isBlank()) title = "Untitled";
        return !charts.isEmpty();
    }

    // ---------------------------------------------------------------- saving and loading

    private static double round(double v) { return Math.round(v * 10) / 10.0; }
    private static JsonArray row(Object... v) {
        JsonArray a = new JsonArray();
        for (Object o : v) if (o instanceof Number n) { if (n.doubleValue() == Math.rint(n.doubleValue())) a.add(n.longValue()); else a.add(n); } else a.add(String.valueOf(o));
        return a;
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("format", 1);
        o.addProperty("title", title);
        o.addProperty("artist", artist);
        o.addProperty("source", source);
        if (!pack.isBlank()) { o.addProperty("pack", pack); o.addProperty("order", order); }
        o.addProperty("length", round(length));
        JsonArray a = new JsonArray();
        for (double[] t : timing) a.add(row(round(t[0]), t[1]));
        o.add("timing", a);
        if (!lyrics.isEmpty()) { a = new JsonArray(); for (Object[] l : lyrics) a.add(row(round((double) l[0]), l[1])); o.add("lyrics", a); }
        if (!focus.isEmpty()) { a = new JsonArray(); for (double[] f : focus) a.add(row(round(f[0]), f[1])); o.add("focus", a); }
        if (scene) o.addProperty("scene", true);
        if (preview >= 0) o.addProperty("preview", round(preview));
        if (!cues.isEmpty()) { a = new JsonArray(); for (Cue c : cues) a.add(row(round(c.time()), c.type(), c.who(), c.text(), Math.round(c.a() * 1000) / 1000.0, Math.round(c.b() * 1000) / 1000.0)); o.add("cues", a); }
        if (!pictures.isEmpty()) { a = new JsonArray(); for (String p : pictures) a.add(p); o.add("pictures", a); }
        a = new JsonArray();
        for (Stem s : stems) { JsonObject j = new JsonObject(); j.addProperty("file", s.file); if (s.part != null) j.addProperty("part", s.part); a.add(j); }
        o.add("audio", a);
        if (!synth.isEmpty()) {
            a = new JsonArray();
            for (SynthTrack t : synth) {
                JsonObject j = new JsonObject();
                j.addProperty("program", t.program);
                if (t.drums) j.addProperty("drums", true);
                if (t.part != null) j.addProperty("part", t.part);
                JsonArray n = new JsonArray();
                for (double[] x : t.notes) n.add(row(round(x[0]), round(x[1]), x[2], Math.round(x[3] * 100) / 100.0));
                j.add("notes", n);
                a.add(j);
            }
            o.add("synth", a);
        }
        JsonObject cs = new JsonObject();
        charts.forEach((name, c) -> {
            JsonObject cj = new JsonObject();
            cj.addProperty("speed", c.speed);
            JsonObject ps = new JsonObject();
            for (Part p : c.parts.values()) {
                JsonObject pj = new JsonObject();
                pj.addProperty("name", p.name);
                pj.addProperty("instrument", p.instrument);
                pj.addProperty("lanes", p.lanes);
                JsonArray n = new JsonArray();
                for (Note x : p.notes) n.add(x.kind() != Kind.NORMAL ? row(round(x.time()), x.lane(), round(x.length()), x.pitch(), x.kind().ordinal()) : x.pitch() >= 0 ? row(round(x.time()), x.lane(), round(x.length()), x.pitch()) : row(round(x.time()), x.lane(), round(x.length())));
                pj.add("notes", n);
                ps.add(p.id, pj);
            }
            cj.add("parts", ps);
            cs.add(name, cj);
        });
        o.add("charts", cs);
        return o;
    }

    private static String str(JsonObject o, String k, String d) { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() ? e.getAsString() : d; }
    private static double num(JsonObject o, String k, double d) { JsonElement e = o.get(k); return e != null && e.isJsonPrimitive() ? e.getAsDouble() : d; }

    public static Song fromJson(String text) {
        JsonObject o = JsonParser.parseString(text).getAsJsonObject();
        if (!o.has("charts") || !o.has("format")) throw new IllegalArgumentException("not a Rhythm Mod song");
        Song s = new Song();
        s.title = str(o, "title", "Untitled");
        s.artist = str(o, "artist", "");
        s.source = str(o, "source", "");
        s.pack = str(o, "pack", "");
        s.order = (int) num(o, "order", 0);
        s.length = num(o, "length", 0);
        if (o.has("timing")) for (JsonElement e : o.getAsJsonArray("timing")) s.timing.add(new double[]{e.getAsJsonArray().get(0).getAsDouble(), e.getAsJsonArray().get(1).getAsDouble()});
        if (o.has("lyrics")) for (JsonElement e : o.getAsJsonArray("lyrics")) s.lyrics.add(new Object[]{e.getAsJsonArray().get(0).getAsDouble(), e.getAsJsonArray().get(1).getAsString()});
        if (o.has("focus")) for (JsonElement e : o.getAsJsonArray("focus")) s.focus.add(new double[]{e.getAsJsonArray().get(0).getAsDouble(), e.getAsJsonArray().get(1).getAsDouble()});
        s.scene = o.has("scene") && o.get("scene").getAsBoolean();
        s.preview = num(o, "preview", -1);
        if (o.has("cues")) for (JsonElement e : o.getAsJsonArray("cues")) { JsonArray x = e.getAsJsonArray(); if (x.size() >= 6) s.cues.add(new Cue(x.get(0).getAsDouble(), x.get(1).getAsString(), x.get(2).getAsString(), x.get(3).getAsString(), x.get(4).getAsDouble(), x.get(5).getAsDouble())); }
        if (o.has("pictures")) for (JsonElement e : o.getAsJsonArray("pictures")) s.pictures.add(e.getAsString());
        if (o.has("audio")) for (JsonElement e : o.getAsJsonArray("audio")) s.stems.add(new Stem(str(e.getAsJsonObject(), "file", ""), str(e.getAsJsonObject(), "part", null)));
        if (o.has("synth")) for (JsonElement e : o.getAsJsonArray("synth")) {
            JsonObject j = e.getAsJsonObject();
            SynthTrack t = new SynthTrack();
            t.program = (int) num(j, "program", 0);
            t.drums = j.has("drums") && j.get("drums").getAsBoolean();
            t.part = str(j, "part", null);
            for (JsonElement n : j.getAsJsonArray("notes")) {
                JsonArray x = n.getAsJsonArray();
                t.notes.add(new double[]{x.get(0).getAsDouble(), x.get(1).getAsDouble(), x.get(2).getAsDouble(), x.size() > 3 ? x.get(3).getAsDouble() : .8});
            }
            s.synth.add(t);
        }
        for (Map.Entry<String, JsonElement> ce : o.getAsJsonObject("charts").entrySet()) {
            JsonObject cj = ce.getValue().getAsJsonObject();
            Chart c = new Chart();
            c.speed = num(cj, "speed", 1);
            for (Map.Entry<String, JsonElement> pe : cj.getAsJsonObject("parts").entrySet()) {
                JsonObject pj = pe.getValue().getAsJsonObject();
                Part p = new Part(pe.getKey(), str(pj, "name", pe.getKey()), str(pj, "instrument", "microphone"));
                p.lanes = (int) num(pj, "lanes", 4);
                for (JsonElement n : pj.getAsJsonArray("notes")) {
                    JsonArray x = n.getAsJsonArray();
                    p.notes.add(new Note(x.get(0).getAsDouble(), x.get(1).getAsInt(), x.size() > 2 ? x.get(2).getAsDouble() : 0, x.size() > 3 ? x.get(3).getAsInt() : -1, x.size() > 4 ? Kind.of(x.get(4).getAsInt()) : Kind.NORMAL));
                }
                c.add(p);
            }
            s.charts.put(ce.getKey(), c);
        }
        if (!s.tidy()) throw new IllegalArgumentException("the song has no notes");
        return s;
    }
}
