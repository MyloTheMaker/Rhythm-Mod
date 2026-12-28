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
            if (!s.tidy()) throw new IllegalStateException(s.title);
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
