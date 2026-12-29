package dev.rhythmmod.song;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;

/** Turns tools/make_songs.py's output into the songs that ship with the mod: DemoSongs demos.json resources/assets/rhythmmod/songs */
public final class DemoSongs {
    public static void main(String[] a) throws Exception {
        Path out = Path.of(a[1]);
        Files.createDirectories(out);
        StringBuilder list = new StringBuilder();
        for (JsonElement e : JsonParser.parseString(Files.readString(Path.of(a[0]))).getAsJsonArray()) {
            JsonObject o = e.getAsJsonObject();
            Song s = new Song();
            s.title = o.get("title").getAsString();
            s.artist = o.get("artist").getAsString();
            s.source = "Comes with the mod";
            s.pack = o.get("pack").getAsString();
            s.order = o.get("order").getAsInt();
            s.timing.add(new double[]{0, o.get("bpm").getAsDouble()});
            for (JsonElement f : o.getAsJsonArray("focus")) s.focus.add(new double[]{f.getAsJsonArray().get(0).getAsDouble(), f.getAsJsonArray().get(1).getAsDouble()});
            for (JsonElement t : o.getAsJsonArray("tracks")) {
                JsonObject j = t.getAsJsonObject();
                SynthTrack st = new SynthTrack();
                st.program = j.get("program").getAsInt();
                st.drums = j.get("drums").getAsBoolean();
                for (JsonElement n : j.getAsJsonArray("notes")) { var x = n.getAsJsonArray(); st.notes.add(new double[]{x.get(0).getAsDouble(), x.get(1).getAsDouble(), x.get(2).getAsDouble(), x.get(3).getAsDouble()}); }
                s.synth.add(st);
                String name = j.get("name").getAsString();
                if (!name.equals("Backing")) Charter.partFrom(s, st, name, j.get("instrument").getAsString());
            }
            for (JsonElement c : o.getAsJsonArray("cues")) { var x = c.getAsJsonArray(); s.cues.add(new Cue(x.get(0).getAsDouble(), x.get(1).getAsString(), x.get(2).getAsString(), x.get(3).getAsString(), x.get(4).getAsDouble(), x.get(5).getAsDouble())); }
            if (!s.tidy()) throw new IllegalStateException(s.title);
            // special notes and mines, only for the one who plays against the others; fewer of them when it's easy
            double beat = 60000 / o.get("bpm").getAsDouble();
            int level = 0;
            for (Chart c : s.charts.values()) {
                Part p = c.parts.get("player");
                java.util.Random r = new java.util.Random(4);
                if (p == null) break;
                for (JsonElement w : o.getAsJsonArray("echo")) { // you play exactly what they just played
                    var x = w.getAsJsonArray();
                    double from = x.get(0).getAsDouble() * beat - 5, len = x.get(1).getAsDouble() * beat;
                    p.notes.removeIf(n -> n.time() >= from + len && n.time() < from + 2 * len);
                    for (Note n : java.util.List.copyOf(c.parts.get("opponent").notes)) if (n.time() >= from && n.time() < from + len) p.notes.add(n.at(n.time() + len));
                    p.tidy();
                }
                for (JsonElement w : o.getAsJsonArray("special")) {
                    var x = w.getAsJsonArray();
                    double from = x.get(0).getAsDouble() * beat - 5, to = x.get(1).getAsDouble() * beat - 5;
                    Part q = new Part(p.id, p.name, p.instrument).lanes(p.lanes);
                    for (Note n : p.notes) if (n.time() >= from && n.time() < to) q.notes.add(n);
                    p.notes.removeAll(q.notes);
                    int every = x.get(2).getAsInt() + (level == 0 ? 3 : 0);
                    if (x.size() > 3) { Kind[] ks = java.util.Arrays.stream(x.get(3).getAsString().split(" ")).map(Kind::valueOf).toArray(Kind[]::new); Twists.special(q, r, every, ks); } else Twists.special(q, r, every);
                    p.notes.addAll(q.notes);
                }
                p.tidy();
                for (JsonElement w : o.getAsJsonArray("mines")) { var x = w.getAsJsonArray(); Twists.mines(s, p, r, x.get(0).getAsDouble() * beat, x.get(1).getAsDouble() * beat - 5, x.get(2).getAsDouble() * (level == 0 ? .5 : 1)); }
                for (JsonElement w : o.getAsJsonArray("doubles")) { // two at once on the strong beats
                    var x = w.getAsJsonArray();
                    java.util.List<Note> more = new java.util.ArrayList<>();
                    for (Note n : p.notes) { double b = n.time() / beat; if (b >= x.get(0).getAsDouble() - .01 && b < x.get(1).getAsDouble() && Math.abs(b / x.get(2).getAsDouble() - Math.rint(b / x.get(2).getAsDouble())) < .02 && !n.kind().avoid()) more.add(new Note(n.time(), 3 - n.lane(), 0, -1)); }
                    p.notes.addAll(more);
                    p.tidy();
                }
                level++;
            }
            String id = s.title.toLowerCase().replace(' ', '_');
            Files.writeString(out.resolve(id + ".json"), s.toJson().toString());
            list.append(id).append('\n');
            System.out.printf("%s: %.0f s%n", s.title, s.length / 1000);
            s.charts.forEach((k, c) -> { StringBuilder b = new StringBuilder("  " + k); c.parts.values().forEach(p -> b.append("  ").append(p.id).append(' ').append(p.notes.size())); System.out.println(b); });
            if (a.length > 2) { short[] pcm = Synth.render(s.synth, s.length); java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(pcm.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN); for (short v : pcm) b.putShort(v); Files.write(Path.of(a[2], id + ".pcm"), b.array()); }
        }
        Files.writeString(out.resolve("list.txt"), list.toString().trim());
    }
}
