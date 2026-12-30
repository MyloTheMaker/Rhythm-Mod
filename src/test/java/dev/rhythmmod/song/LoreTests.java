package dev.rhythmmod.song;

import dev.rhythmmod.song.imports.Bundle;
import dev.rhythmmod.song.imports.Draft;
import dev.rhythmmod.song.imports.Importer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Dialogue: our own format, and what the FNF engines have. */
final class LoreTests {
    private static void ok(boolean b, String s) { SongTests.ok(b, s); }
    private static byte[] sheet() throws Exception { // red on the left, green on its side on the right
        BufferedImage i = new BufferedImage(60, 40, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 60; x++) for (int y = 0; y < 40; y++) i.setRGB(x, y, x < 20 ? 0xFFFF0000 : x < 40 ? 0xFF00FF00 : 0xFF0000FF);
        ByteArrayOutputStream o = new ByteArrayOutputStream(); javax.imageio.ImageIO.write(i, "png", o); return o.toByteArray();
    }
    private static final String CHART = "{\"song\":{\"song\":\"Tale\",\"bpm\":120,\"speed\":2,\"player1\":\"bf\",\"player2\":\"old-king\",\"notes\":[{\"mustHitSection\":true,\"sectionNotes\":[[0,0,0],[500,1,0],[1000,5,0]]}]}}",
        XML = "<TextureAtlas><SubTexture name=\"king talk0000\" x=\"0\" y=\"0\" width=\"20\" height=\"40\"/><SubTexture name=\"king angry0000\" x=\"20\" y=\"0\" width=\"20\" height=\"30\" rotated=\"true\"/></TextureAtlas>";
    private static Draft one(Object... f) throws Exception {
        Bundle b = new Bundle("lore");
        for (int i = 0; i < f.length; i += 2) if (f[i + 1] instanceof byte[] d) b.add((String) f[i], d); else b.add((String) f[i], (String) f[i + 1]);
        Importer.Result r = Importer.read(b);
        ok(r.songs.size() == 1 && r.problems.isEmpty(), "a song with a story " + r.problems);
        return r.songs.get(0);
    }
    private static String lines(java.util.List<Talk.Line> l) { StringBuilder s = new StringBuilder(); for (Talk.Line x : l) s.append(x.who()).append('[').append(x.mood()).append("]").append(x.text()).append('|'); return s.toString(); }

    static void all() throws Exception {
        Talk t = Talk.parse("# note\nVee: Hi: there\nYou [happy]: Yes\nOnce upon a time.\n: Odd: narrator\n\n== After the song ==\nVee: Bye\n@right Pico\n@face Vee [mad] = a.png\n@face Vee = b.png\n@face X = ../c.png\n");
        ok(lines(t.before).equals("Vee[]Hi: there|You[happy]Yes|[]Once upon a time.|[]Odd: narrator|") && lines(t.after).equals("Vee[]Bye|"), "own format " + lines(t.before));
        ok(t.faces.size() == 2 && t.face(new Talk.Line("vee", "mad", "")).equals("a.png") && t.face(new Talk.Line("Vee", "sad", "")).equals("b.png") && t.onRight("You") && t.onRight("pico") && !t.onRight("Vee"), "faces and sides " + t.faces);
        Talk u = Talk.parse(t.text());
        ok(u.text().equals(t.text()) && lines(u.before).equals(lines(t.before)), "writes what it reads");
        for (String n : new String[]{"warm_up", "backstage", "spotlight", "loose_wires", "channel_surfing", "glitch_in_the_system", "power_cut", "follow_me", "daybreak", "small_steps", "turn_around", "out_of_orbit", "mind_the_gap", "tunnel_vision", "end_of_the_line", "winner_stays_on", "love_all", "one_more_ledge"}) {
            Talk x = Talk.parse(Files.readString(Path.of(Files.isDirectory(Path.of("src/main/resources")) ? "src/main/resources/assets/rhythmmod/songs" : "/home/claude/rhythm-mod/src/main/resources/assets/rhythmmod/songs", n + ".dialogue.txt")));
            ok(x.before.size() >= 4 && x.before.stream().allMatch(l -> l.who().matches("|Vee|You|Virus|Mirror You|Juno|Moth|Cinder|Brook|Otis")), "our story " + n + " " + lines(x.before));
        }
        // Psych
        Draft d = one("mods/m/data/tale/tale.json", CHART, "mods/m/songs/tale/Inst.ogg", "x",
            "mods/m/data/tale/dialogue.json", "{\"dialogue\":[{\"portrait\":\"king\",\"expression\":\"talk\",\"text\":\"Who\\ngoes: there?\",\"boxState\":\"normal\",\"speed\":0.05},{\"portrait\":\"bf\",\"expression\":\"hey\",\"text\":\"beep\"},{\"portrait\":\"king\",\"expression\":\"angry\",\"text\":\"OUT!\",\"boxState\":\"angry\"}]}",
            "mods/m/data/tale/dialogue_es.json", "{\"dialogue\":[{\"portrait\":\"king\",\"text\":\"Hola\"}]}",
            "mods/m/data/tale/bye.dialogue.json", "{\"dialogue\":[{\"portrait\":\"king\",\"expression\":\"talk\",\"text\":\"Fine.\"}]}",
            "mods/m/data/tale/script.lua", "function onStartCountdown()\n startDialogue('dialogue', 'breakfast')\nend\nfunction onEndSong()\n if not said then\n  startDialogue('bye.dialogue', '')\n end\nend",
            "mods/m/images/dialogue/king.json", "{\"image\":\"King_Dialogue\",\"animations\":[{\"anim\":\"angry\",\"loop_name\":\"king angry\"},{\"anim\":\"talk\",\"loop_name\":\"king talk\"}]}",
            "mods/m/images/dialogue/King_Dialogue.png", sheet(), "mods/m/images/dialogue/King_Dialogue.xml", XML);
        ok(d.talk != null && lines(d.talk.before).equals("King[talk]Who goes: there?|Boyfriend[hey]beep|King[angry]OUT!|") && lines(d.talk.after).equals("King[talk]Fine.|"), "psych dialogue " + (d.talk == null ? null : lines(d.talk.before) + " / " + lines(d.talk.after)));
        if (d.talk == null) return;
        ok(d.faces.size() == 2, "psych portraits " + d.talk.faces);
        BufferedImage a = javax.imageio.ImageIO.read(new ByteArrayInputStream(d.faces.get(d.talk.faces.get("King [talk]")))), z = javax.imageio.ImageIO.read(new ByteArrayInputStream(d.faces.get(d.talk.faces.get("King [angry]"))));
        ok(a.getWidth() == 20 && a.getHeight() == 40 && a.getRGB(5, 5) == 0xFFFF0000 && z.getWidth() == 30 && z.getHeight() == 20 && z.getRGB(15, 10) == 0xFF00FF00, "cut out of the sheet " + a.getWidth() + "x" + a.getHeight() + " " + z.getWidth() + "x" + z.getHeight() + " " + Integer.toHexString(z.getRGB(15, 10)));
        // kept on disk, without changing which song it is; given on with it; added to one that's there already
        Path dir = Files.createTempDirectory("lore");
        Bundle music = new Bundle("m"); music.add("mods/m/songs/tale/Inst.ogg", "x");
        Path at = Store.save(d, music, dir, null);
        String id = Store.load(at).id;
        ok(Files.exists(at.resolve("dialogue.txt")) && Files.exists(at.resolve("face1.png")) && lines(Talk.parse(Files.readString(at.resolve("dialogue.txt"))).before).equals(lines(d.talk.before)), "the story is kept");
        Path zip = Store.share(at, Files.createTempDirectory("share"));
        try (Bundle b = Bundle.open(zip)) { Draft q = Importer.read(b).songs.get(0); ok(q.talk != null && q.faces.size() == 2 && lines(q.talk.after).equals("King[talk]Fine.|"), "the story is shared"); Files.delete(at.resolve("dialogue.txt")); ok(Store.save(q, b, dir, null).equals(at) && Files.exists(at.resolve("dialogue.txt")) && Store.load(at).id.equals(id), "a song that's there gets its story"); }
        Store.delete(dir);
        // the old way
        d = one("assets/data/tale/tale.json", CHART, "assets/songs/tale/Inst.ogg", "x", "assets/data/tale/taleDialogue.txt", ":dad:Halt.\n:bf:Bep.\nBop.\n", "assets/data/tale/end-dialogue.txt", ":dad:Well sung.", "assets/images/portraits/bfPortrait.png", sheet());
        ok(d.talk != null && lines(d.talk.before).equals("Old King[]Halt.|Boyfriend[]Bep.|Boyfriend[]Bop.|") && lines(d.talk.after).equals("Old King[]Well sung.|") && d.faces.size() == 1 && d.talk.faces.containsKey("Boyfriend"), "old dialogue " + (d.talk == null ? null : lines(d.talk.before) + d.talk.faces));
        // the base game
        d = one("data/songs/tale/tale-chart.json", "{\"scrollSpeed\":{\"default\":1},\"events\":[],\"notes\":{\"hard\":[{\"t\":0,\"d\":0},{\"t\":500,\"d\":5}]}}", "data/songs/tale/tale-metadata.json", "{\"songName\":\"Tale\",\"timeChanges\":[{\"t\":0,\"bpm\":120}],\"playData\":{\"characters\":{\"player\":\"pico\",\"opponent\":\"king\"}}}", "songs/tale/Inst.ogg", "x",
            "data/dialogue/conversations/tale.json", "{\"version\":\"1.0.0\",\"dialogue\":[{\"speaker\":\"king\",\"speakerAnimation\":\"angry\",\"text\":[\"Go.\",\" Now!\"]},{\"speaker\":\"pico\",\"text\":[\"No.\"]}]}", "data/dialogue/speakers/king.json", "{\"name\":\"The King\",\"assetPath\":\"dialogue/faces/king\",\"animations\":[{\"name\":\"angry\",\"prefix\":\"king angry\"}]}",
            "images/dialogue/faces/king.png", sheet(), "images/dialogue/faces/king.xml", XML);
        ok(d.talk != null && lines(d.talk.before).equals("The King[angry]Go. Now!|Pico[]No.|") && d.talk.onRight("Pico") && d.faces.size() == 1, "base game conversations " + (d.talk == null ? null : lines(d.talk.before) + d.talk.right + d.talk.faces));
        // Codename
        d = one("songs/tale/charts/hard.json", "{\"strumLines\":[{\"type\":1,\"notes\":[{\"time\":0,\"id\":1},{\"time\":900,\"id\":2}]}],\"scrollSpeed\":2}", "songs/tale/meta.json", "{\"name\":\"tale\",\"bpm\":120}", "songs/tale/song/Inst.ogg", "x",
            "songs/tale/dialogue.xml", "<dialogue><char name=\"dad\"/><line char=\"dad\" bubble=\"normal\">Tea &amp; war?</line>\n<line char=\"bf\" text=\"Tea.\"/></dialogue>", "songs/tale/end-dialogue.xml", "<dialogue><line char=\"dad\">Ha.</line></dialogue>");
        ok(d.talk != null && lines(d.talk.before).equals("Dad[]Tea & war?|Boyfriend[]Tea.|") && lines(d.talk.after).equals("Dad[]Ha.|"), "codename dialogue " + (d.talk == null ? null : lines(d.talk.before)));
        Draft none = one("data/tale/tale.json", CHART, "songs/tale/Inst.ogg", "x", "data/tale/dialogue.txt", "");
        ok(none.talk == null, "no story, no file");
    }
    private LoreTests() {}
}
