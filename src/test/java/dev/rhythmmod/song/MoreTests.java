package dev.rhythmmod.song;

import static dev.rhythmmod.song.FormatTests.zip;
import static dev.rhythmmod.song.SongTests.notes;
import static dev.rhythmmod.song.SongTests.ok;
import static dev.rhythmmod.song.SongTests.one;
import static dev.rhythmmod.song.SongTests.same;

import dev.rhythmmod.song.imports.Bundle;
import dev.rhythmmod.song.imports.Draft;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** The third batch of formats. */
final class MoreTests {
    private static Bundle of(String name, Object... files) { Bundle b = new Bundle(name); for (int i = 0; i < files.length; i += 2) if (files[i + 1] instanceof byte[] d) b.add((String) files[i], d); else b.add((String) files[i], (String) files[i + 1]); return b; }
    private static Draft packed(String file, Object... files) throws Exception {
        Path dir = Files.createTempDirectory("more");
        Files.write(dir.resolve(file), zip(files));
        try (Bundle b = Bundle.open(dir.resolve(file))) { return one(b); } finally { Store.delete(dir); }
    }
    private static String many(int n, java.util.function.IntFunction<String> f) { StringBuilder s = new StringBuilder(); for (int i = 0; i < n; i++) s.append(f.apply(i)); return s.toString(); }

    static void all() throws Exception { games(); sheets(); tracker(); overdrive(); mods(); special(); either(); level(); track(); two(); rails(); editing(); }

    private static String cues(Song s) { StringBuilder o = new StringBuilder(); for (Cue c : s.cues) o.append(Math.round(c.time())).append(' ').append(c.type()).append(c.who().isEmpty() ? "" : " " + c.who()).append(c.text().isEmpty() ? "" : " " + c.text()).append(' ').append(Math.round(c.a() * 100) / 100.0).append(' ').append(Math.round(c.b() * 100) / 100.0).append("; "); return o.toString(); }

    static void mods() throws Exception {
        byte[] png = new byte[64];
        System.arraycopy(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}, 0, png, 0, 8);
        // 120 bpm: a beat is 500 ms, a step 125 ms
        String chart = "{\"song\":{\"song\":\"Mad\",\"bpm\":120,\"speed\":2,\"player1\":\"bf\",\"player2\":\"tricky-clown\",\"events\":[[1000,[[\"Change Character\",\"dad\",\"tricky-demon\"],[\"Screen Shake\",\"0.5, 0.02\",\"\"]]],[2000,[[\"Hell Burst\",\"\",\"\"],[\"Flash Camera\",\"0.7\",\"0xFFFF0000\"],[\"Zorp Quux\",\"\",\"\"]]],[2500,[[\"Change Scroll Speed\",\"1.5\",\"2\"],[\"Show Picture\",\"scary\",\"1\"]]]],"
            + "\"notes\":[{\"mustHitSection\":true,\"sectionNotes\":[[0,0,0],[250,1,0,\"Hurt Note\"],[500,2,0,\"Fire Halo\"],[750,3,0,\"Life Up\"],[1000,0,0,\"Bullet_Note\"],[1250,5,0,\"Pico Sing\"],[1500,6,0,\"\"],[1750,1,0,\"Weird\"]]}]}}";
        Bundle b = of("mad", "data/mad/mad.json", chart, "songs/mad/Inst.ogg", "x", "images/scary.png", png, "images/ui/frame.png", png,
            "custom_notetypes/Weird.lua", "function onCreate()\n for i=0,getProperty('unspawnNotes.length')-1 do\n if getPropertyFromGroup('unspawnNotes', i, 'noteType') == 'Weird' then\n setPropertyFromGroup('unspawnNotes', i, 'ignoreNote', true); -- leave it\n setPropertyFromGroup('unspawnNotes', i, 'missHealth', '1.5');\n end end end",
            "custom_events/Hell Burst.lua", "function onEvent(name, value1, value2)\n if name == 'Hell Burst' then cameraShake('game', 0.03, 1.2) end end",
            "data/mad/script.lua", "local x = 1\nfunction onCreate()\n makeLuaSprite('frame', 'ui/frame', 0, 0)\n setObjectCamera('frame', 'hud')\n makeLuaSprite('sky', 'scary', 0, 0)\nend\nfunction onStepHit()\n if curStep == 64 then\n  cameraFlash('hud', 'FFFFFF', 0.8, true)\n  addLuaSprite('frame', true)\n  addLuaSprite('sky', false)\n end\n if curStep == 80 or curStep == 96 then\n  triggerEvent('Add Camera Zoom', '0.05', '')\n  doTweenAlpha('a', 'camHUD', 0, 1.5, 'linear')\n end\nend\nfunction onBeatHit()\n if curBeat == 40 then setProperty('defaultCamZoom', 1.3) setProperty('songSpeed', 3) end\nend");
        Draft d = one(b);
        if (d == null) return;
        List<Note> me = notes(d, "normal", "player");
        ok(me.stream().map(n -> n.kind().name()).toList().toString().equals("[NORMAL, MINE, DEATH, HEAL, MUST, DEATH]"), "note types " + me);
        String c = cues(d.song);
        for (String want : new String[]{"1000 singer opponent Tricky Demon", "1000 shake 0.5 0.8", "2000 shake 1.2 1.2", "2000 flash FF0000 0.7", "2500 speed 1.5 2.0", "2500 picture images/scary.png 1.0 1.0", "1190 singer opponent Pico", "1440 singer opponent 0.0", "8000 flash FFFFFF 0.8", "8000 picture images/ui/frame.png 0.0 1.0", "10000 zoom 0.2", "12000 zoom 0.2", "10000 hud 0.0 1.5", "20000 zoomto 1.3", "20000 speed 1.5"}) ok(c.contains(want), "mod event: " + want + " in " + c);
        ok(!c.contains("8000 picture images/scary"), "scenery isn't an overlay");
        ok(d.notes.toString().contains("Zorp Quux"), "what wasn't understood is said: " + d.notes);
        ok(d.song.charts.get("normal").parts.get("opponent").name.equals("Tricky Clown"), "names of singers");
        Path dir = Files.createTempDirectory("mods");
        Song s = Store.load(Store.save(d, b, dir, null));
        ok(s.pictures.size() == 2 && s.cues.stream().filter(q -> q.type().equals("picture")).allMatch(q -> q.text().matches("picture\\d\\.png")) && s.cues.size() == d.song.cues.size(), "pictures are kept " + s.pictures);
        ok(s.charts.get("normal").parts.get("player").notes.get(2).kind() == Kind.DEATH, "note types are kept");
        Store.delete(dir);
        d = one(of("vs", "x-chart.json", "{\"scrollSpeed\":{\"default\":1},\"events\":[{\"t\":500,\"e\":\"ZoomCamera\",\"v\":{\"zoom\":1.2,\"duration\":8,\"ease\":\"linear\"}},{\"t\":800,\"e\":\"PlayAnimation\",\"v\":{\"target\":\"bf\",\"anim\":\"hey\",\"force\":true}}],\"notes\":{\"hard\":[{\"t\":0,\"d\":0,\"k\":\"alt\"},{\"t\":400,\"d\":1}]}}", "x-metadata.json", "{\"songName\":\"X\",\"timeChanges\":[{\"t\":0,\"bpm\":120}],\"playData\":{\"characters\":{\"player\":\"pico\"}}}", "Inst.ogg", "x",
            "scripts/songs/x.hxc", "class X extends Song { function onStepHit(e) { switch (e.step) { case 32: camHUD.flash(0xFFFFFFFF, 0.5); case 48, 64: FlxG.camera.shake(0.02, 0.3); } } }"));
        if (d != null) { c = cues(d.song); ok(c.contains("500 zoomto 1.2 1.0") && c.contains("800 pose player hey") && c.contains("4000 flash FFFFFF 0.5") && c.contains("6000 shake") && c.contains("8000 shake"), "base game events " + c); ok(notes(d, "hard", "player").get(0).kind() == Kind.ALT, "alt notes"); }
    }

    static void two() throws Exception {
        for (int lanes = 4; lanes <= 9; lanes++) {
            java.util.Random r = new java.util.Random(lanes);
            Part p = new Part("player", "P", "piano").lanes(lanes);
            double t = 1000;
            for (int i = 0; i < 1500; i++) { p.notes.add(new Note(t, r.nextInt(lanes), r.nextInt(4) == 0 ? 200 + r.nextInt(900) : 0, -1, r.nextInt(12) == 0 ? Kind.MINE : r.nextInt(9) == 0 ? Kind.GOLD : Kind.NORMAL)); if (r.nextInt(3) > 0) t += new int[]{90, 120, 250, 500}[r.nextInt(4)]; }
            p.tidy();
            java.util.Set<Double> was = new java.util.TreeSet<>(); for (Note n : p.notes) if (!n.kind().avoid()) was.add(n.time());
            Twists.two(p);
            double[] end = {-1e9, -1e9}, last = {-1e9, -1e9};
            int bad = 0; for (Note n : p.notes) { if (n.time() < end[n.lane()]) bad++; if (!n.kind().avoid()) { if (n.time() - last[n.lane()] < 35) bad++; last[n.lane()] = n.time(); } end[n.lane()] = n.end(); }
            java.util.Set<Double> now = new java.util.TreeSet<>(); for (Note n : p.notes) if (!n.kind().avoid()) now.add(n.time());
            ok(p.lanes == 2 && bad == 0 && now.size() >= was.size() * .97 && was.containsAll(now), lanes + " lanes as two: " + p.notes.size() + " notes, " + bad + " in each other's way, " + now.size() + " of " + was.size() + " moments kept");
        }
        Song s = new Song(); s.title = "T"; s.length = 9000; s.timing.add(new double[]{0, 120}); Part p = new Part("player", "P", "piano"); Chart c = new Chart(); c.add(p); s.charts.put("normal", c);
        for (int i = 0; i < 8; i++) p.notes.add(new Note(i * 500, i % 4, 0, -1));
        Song o = Twists.apply(s, java.util.Set.of("two"), true);
        ok(o.charts.get("normal").parts.get("player").lanes == 2 && s.charts.get("normal").parts.get("player").lanes == 4, "a copy with two buttons");
        ok(o.charts.get("normal").parts.get("player").notes.stream().map(Note::lane).toList().equals(java.util.List.of(0, 0, 1, 1, 0, 0, 1, 1)), "left is left and right is right");
        Song k = Song.fromJson(o.toJson().toString()); ok(k.charts.get("normal").parts.get("player").lanes == 2, "and it stays that way when it's saved");
        ok(Twists.apply(s, java.util.Set.of("two"), false) == s, "not with others");
    }
    static void rails() throws Exception {
        java.nio.file.Path at = java.nio.file.Path.of(java.nio.file.Files.isDirectory(java.nio.file.Path.of("src/main/resources")) ? "src/main/resources/assets/rhythmmod/songs" : "../rhythm-mod/src/main/resources/assets/rhythmmod/songs");
        int songs = 0, targets = 0;
        for (String n : java.nio.file.Files.readString(at.resolve("list.txt")).split("\n")) {
            Song s = Twists.apply(Song.fromJson(java.nio.file.Files.readString(at.resolve(n.trim() + ".json"))), java.util.Set.of("rails"), true);
            for (var c : s.charts.entrySet()) for (Part p : c.getValue().parts.values()) {
                Rails q = new Rails(p); songs++;
                int bad = 0; Note was = null; int wasAt = -1; double fast = 0;
                for (int i = 0; i < p.notes.size(); i++) {
                    Note x = p.notes.get(i);
                    for (double t = x.time(); t <= x.end(); t += 100) { double[] a = q.at(i, 0, t); if (Math.abs(a[0]) > 1.3 || a[1] < -.8 || a[1] > .35) bad++; }
                    if (x.kind().avoid()) continue;
                    targets++;
                    double[] a = q.at(i, 0, x.time()), e = q.eye(x.time(), 1700);
                    if (Math.hypot(a[0] - e[0], a[1] - e[1]) > .02) bad++;
                    if (was != null) {
                        double[] b = q.at(wasAt, 0, was.end());
                        double gap = x.time() - was.end(), d = Math.hypot(a[0] - b[0], a[1] - b[1]);
                        if (x.time() - was.time() < Rails.gap(c.getKey()) - 2 || gap < 140) bad++;
                        if (d < .12) bad++;
                        fast = Math.max(fast, d / gap * 1000);
                    }
                    was = x; wasAt = i;
                }
                ok(bad == 0 && fast < 3 && !p.notes.isEmpty(), n + " " + c.getKey() + " " + p.id + " on rails: " + bad + " bad, " + p.notes.size() + " targets, the hand goes " + fast);
            }
        }
        System.out.println("rails: " + songs + " parts, " + targets + " targets");
        // a hold can be lost and caught again
        Part p = new Part("player", "P", "piano"); p.notes.add(new Note(1000, 1, 2000, 60)); p.notes.add(new Note(5000, 2, 0, 64)); Run r = new Run(p);
        r.shoot(0, 1030); ok(r.last == Run.Judge.SICK && r.holding(1) == 0 && r.offCount == 1, "shot and held"); r.release(1, 1500); ok(r.slipping(1), "lost it"); r.press(1, 1540); ok(!r.slipping(1) && r.held(1), "back on it");
    }
    static void track() throws Exception {
        java.util.Random r = new java.util.Random(3);
        Song s = new Song(); s.title = "T"; s.timing.add(new double[]{200, 130}); s.timing.add(new double[]{20000, 97});
        Part p = new Part("player", "P", "piano");
        double b = 0;
        for (int i = 0; i < 400; i++) { double g = new double[]{.25, .5, .5, .5, 1, 1, .75, 2, 1 / 3., 4}[r.nextInt(10)], t = Twists.time(s, b), len = g > 2 && r.nextBoolean() ? Twists.time(s, b + g - .5) - t : 0; p.notes.add(new Note(t, r.nextInt(4), len, -1)); b += g; }
        for (int k = 0; k < 4; k++) {
            int how = k;
            Track.Plan plan = new Track.Plan(t -> how == 1 && t > 9000 ? 2 : 1, t -> how == 2 && t > 5000 && t < 30000, t -> how == 3 && (int) (t / 100) % 5 == 0);
            Level l = new Level(Track.lay(s, Track.beats(p), plan));
            Part q = Track.notes(l, "player", "P", "piano");
            double worst = 0;
            for (int i = 0; i < Math.min(q.notes.size(), p.notes.size()); i++) worst = Math.max(worst, Math.abs(q.notes.get(i).time() - p.notes.get(i).time()));
            ok(q.notes.size() == p.notes.size() && worst < .5, "a path for the notes, kind " + k + ": " + q.notes.size() + ", off by " + worst);
            int bad = 0; for (int i = 0; i + 1 < l.n; i++) { if (l.mid[i]) continue; double a = Math.toRadians(l.angle(l.time[i + 1] - 1e-6)); if (Math.hypot(l.x[i] + Math.cos(a) - l.x[i + 1], l.y[i] + Math.sin(a) - l.y[i + 1]) > .01) bad++; }
            same(bad, 0, "the planets land on it");
        }
        Track t = new Track(Track.lay(s, Track.beats(p), Track.Plan.PLAIN));
        double[] was = t.now.time.clone();
        t.toggle(20, "Twirl");
        ok(java.util.stream.IntStream.range(0, was.length).allMatch(i -> Math.abs(was[i] - t.now.time[i]) < .5) && t.now.cw[25] != new Level(Track.lay(s, Track.beats(p), Track.Plan.PLAIN)).cw[25], "a twirl mirrors the rest and keeps the time");
        ok(t.undo() && t.redo() && t.undo(), "undo");
        int n = t.now.n, i0 = 10; while (t.events(i0).stream().anyMatch(x -> x.get("eventType").getAsString().matches("Pause|Hold")) || t.now.mid[i0 - 1]) i0++;
        int at = t.addBeats(i0, .5);
        ok(at == i0 + 1 && t.now.n == n + 1 && Math.abs(t.now.time[at] - t.now.time[i0] - 30000 / t.now.bpm[i0]) < .01, "a new tile of half a beat");
        t.remove(at); ok(t.now.n == n && Math.abs(t.now.time[50] - was[50]) < .01, "and away again");
        double len = t.now.time[41] - t.now.time[40]; t.swing(40, 45); ok(Math.abs(t.now.time[41] - t.now.time[40] - len) > 1 && Math.abs((t.now.time[60] - t.now.time[41]) - (was[60] - was[41])) < .5, "swinging the rest changes one tile");
        t.put(Track.event(30, "Flash")); double when = t.now.time[30];
        List<double[]> half = new java.util.ArrayList<>(Track.beats(p)); half.removeIf(x -> r.nextInt(4) == 0);
        t.again(s, half); JsonOne: for (var e : t.actions()) if (e.getAsJsonObject().get("eventType").getAsString().equals("Flash")) { ok(Math.abs(t.now.time[e.getAsJsonObject().get("floor").getAsInt()] - when) < 2500, "events stay where they were"); break JsonOne; }
    }
    static Level path(String angles, String actions) { return new Level(com.google.gson.JsonParser.parseString("{\"angleData\":[" + angles + "],\"settings\":{\"bpm\":120},\"actions\":[" + actions + "]}").getAsJsonObject()); }
    static void level() throws Exception {
        String j = "{\"angleData\":[0,0,90,999,0,0,0,0,0,0],\"settings\":{\"song\":\"L\",\"songFilename\":\"a.ogg\",\"bpm\":120,\"offset\":1000,\"pitch\":100,\"trackColor\":\"ff0000\",\"trackColorType\":\"Stripes\",\"secondaryTrackColor\":\"00ff00\",\"backgroundColor\":\"102030\",\"bgImage\":\"bg.jpg\",\"relativeTo\":\"Player\",\"zoom\":150,\"trackAnimation\":\"Fade\",\"beatsAhead\":2},"
            + "\"actions\":[{\"floor\":2,\"eventType\":\"MoveTrack\",\"startTile\":[0,\"ThisTile\"],\"endTile\":[1,\"ThisTile\"],\"duration\":2,\"positionOffset\":[null,3],\"opacity\":50,\"ease\":\"Linear\",\"angleOffset\":0},"
            + "{\"floor\":2,\"eventType\":\"MoveCamera\",\"duration\":0,\"relativeTo\":\"Tile\",\"position\":[1,2],\"rotation\":30,\"zoom\":200,\"ease\":\"Linear\"},{\"floor\":5,\"eventType\":\"MoveCamera\",\"duration\":1,\"relativeTo\":\"Player\",\"position\":[0,0],\"ease\":\"Linear\"},"
            + "{\"floor\":5,\"eventType\":\"SetFilter\",\"filter\":\"VHS\",\"enabled\":\"Enabled\",\"intensity\":80,\"duration\":0,\"eventTag\":\"go\"},{\"floor\":5,\"eventType\":\"Flash\",\"plane\":\"Foreground\",\"startColor\":\"ffffff\",\"startOpacity\":100,\"endColor\":\"ffffff\",\"endOpacity\":0,\"duration\":1,\"eventTag\":\"go\"},{\"floor\":5,\"eventType\":\"RepeatEvents\",\"repetitions\":2,\"interval\":2,\"tag\":\"go\"},"
            + "{\"floor\":4,\"eventType\":\"MoveDecorations\",\"tag\":\"star\",\"duration\":1,\"positionOffset\":[2,0],\"scale\":[200,200],\"opacity\":0,\"ease\":\"Linear\"},{\"floor\":6,\"eventType\":\"Hold\",\"duration\":1},{\"floor\":7,\"eventType\":\"Twirl\"}],"
            + "\"decorations\":[{\"floor\":1,\"eventType\":\"AddDecoration\",\"decorationImage\":\"Star.png\",\"position\":[1,1],\"relativeTo\":\"Tile\",\"scale\":[100,100],\"opacity\":100,\"depth\":3,\"tag\":\"star other\",\"color\":\"ff8000\"},{\"floor\":0,\"eventType\":\"AddText\",\"decText\":\"hi\",\"depth\":-5,\"tag\":\"t\"}]}";
        Level l = new Level(com.google.gson.JsonParser.parseString(j).getAsJsonObject());
        ok(l.n == 11 && l.mid[3], "tiles");
        same(l.time[1], 1000, "the first tile is at the offset"); same(l.time[2], 1500, "straight on is a beat"); same(l.time[3], 1750, "a left turn is half a beat"); same(l.time[4], 1750, "a midspin takes no time");
        same(l.x[2], 2, "path x"); same(l.y[3], 1, "path y"); ok(Math.abs(l.x[4] - l.x[2]) < 1e-6 && Math.abs(l.y[4] - l.y[2]) < 1e-6, "a midspin hops back");
        // the planet really lands on the next tile, all along
        for (int i = 0; i + 1 < l.n; i++) { if (l.mid[i]) continue; double a = Math.toRadians(l.angle(l.time[i + 1] - 1e-6)); ok(Math.hypot(l.x[i] + Math.cos(a) - l.x[i + 1], l.y[i] + Math.sin(a) - l.y[i + 1]) < .01, "the planet lands on tile " + (i + 1)); }
        same(l.time[7] - l.time[6], 1500, "a hold goes round once more");
        l.at(0);
        double[] c = l.camera(0);
        ok(c[3] == 1.5 && l.tileColor(2, 0) == 0xFF0000 && l.tileColor(3, 0) == 0x00FF00 && l.bgColor == 0x102030, "how it starts");
        ok(l.coming(9, 0) == null && l.coming(1, 900) != null, "tiles appear in time");
        ok(l.sorted().get(0).image.equals("Star.png") && l.images().equals(new java.util.LinkedHashSet<>(List.of("bg.jpg", "Star.png"))), "decorations, back to front");
        l.at(2000);
        same(l.tileY(2), 0 + 1.5, "tiles move"); same(l.tileX(2), 2, "null leaves it"); same(l.coming(2, 2000)[4], .75, "tiles fade");
        c = l.camera(2000);
        ok(Math.abs(c[0] - 3) < 1e-6 && Math.abs(c[1] - 2) < 1e-6 && c[2] == 30 && c[3] == 2, "the camera stands by a tile");
        l.at(l.time[5]);
        ok(l.filter("VHS") == .8 && Math.abs(l.flash(1, l.time[5] + 250)[1] - .5) < .01, "filters and flashes");
        l.at(l.time[5] + 1100);
        ok(l.flash(1, l.time[5] + 1100)[1] > .7, "events repeat");
        var star = l.decos.get(0);
        same(star.get(Level.Deco.X), 3, "decorations move from where they were put"); same(star.get(Level.Deco.SX), 2, "and grow");
        l.at(0);
        ok(star.get(Level.Deco.X) == 1 && l.filter("VHS") == 0 && l.tileY(2) == 0, "going back puts everything back");
        same(new Level(com.google.gson.JsonParser.parseString("{\"pathData\":\"RRU!R5\"}").getAsJsonObject()).n, 7, "older levels");
        Draft messy = one(of("lv", "main.adofai", "\uFEFF{\"angleData\": [0, 0, 90, 0,],,\n\"settings\": {\"requiredMods\": [],,\n\"song\": \"A\nB\", \"bpm\": 120, \"offset\": 10,}\n\"actions\": [{\"floor\": 1, \"eventType\": \"Twirl\"}{\"floor\": 2, \"eventType\": \"Twirl\"},]\n\"decorations\": [\n]\n}\n", "a.ogg", "x"));
        ok(messy != null && messy.level.getAsJsonArray("actions").size() == 2 && messy.song.charts.get("original").parts.get("player").notes.size() == 4, "levels with commas too many and too few");
        dev.rhythmmod.song.imports.Importer.Result bad = dev.rhythmmod.song.imports.Importer.read(of("lv", "main.adofai", "{\"settings\":{\"song\":\"X\"}}", "a.ogg", "x"));
        ok(bad.songs.isEmpty() && bad.looseAudio.isEmpty() && !bad.problems.isEmpty(), "a level that can't be read says so instead of becoming a plain chart");
        Level t = path("0,0,0,0", "{\"floor\":1,\"eventType\":\"SetSpeed\",\"speedType\":\"Multiplier\",\"bpmMultiplier\":2,\"angleOffset\":90}");
        same(t.time[2] - t.time[1], 750 * .5 + 0, "a speed change half way through a tile"); same(t.time[3] - t.time[2], 250, "and what comes after it");
        same(path("0,555,555,555,555,0", "").y[5], 0, "a pentagon closes"); same(path("0,555,555,555,555,0", "").x[5], 1 - 1, "and ends where it began");
        t = path("0,0,999,0,0", "{\"floor\":1,\"eventType\":\"MultiPlanet\",\"planets\":\"ThreePlanets\"}");
        same(t.time[2] - t.time[1], 1000 / 3., "three planets"); same(t.time[3] - t.time[2], 0, "a midspin with three");
        t = path("0,0,0", "{\"floor\":1,\"eventType\":\"FreeRoam\",\"duration\":4}"); same(t.time[2] - t.time[1], 2000, "a free roam lasts what it says");
        var pic = new java.awt.image.BufferedImage(3000, 1500, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(pic, "jpg", out);
        Bundle b = of("lv", "main.adofai", j, "a.ogg", "x", "BG.jpg", out.toByteArray());
        Draft q = one(b);
        if (q == null) return;
        Path dir = Files.createTempDirectory("level"), at = Store.save(q, b, dir, null);
        Song s = Store.load(at);
        ok(s.scene && s.charts.containsKey("original") && s.charts.get("original").parts.get("player").notes.size() == 9, "every tile is a note once " + s.charts.get("original").parts.get("player").notes.size());
        String saved = Files.readString(at.resolve(Store.LEVEL));
        ok(saved.contains("look0.png:1.46") && Files.size(at.resolve("look0.png")) > 100, "pictures come along, not too big: " + saved.substring(0, 60));
        Store.delete(dir);
    }

    static void editing() throws Exception {
        Song s = new Song();
        s.title = "E"; s.timing.add(new double[]{100, 120});
        s.synth.add(new SynthTrack());
        Part p = new Part("player", "P", "piano");
        for (int i = 0; i < 8; i++) p.notes.add(new Note(100 + i * 500, i % 4, 0, -1));
        Chart c = new Chart(); c.add(p); s.charts.put("hard", c); s.tidy();
        Editing e = new Editing(s, "hard", "player");
        same(e.snap(740, 4), 725, "the grid");
        ok(e.toggle(e.snap(740, 4), 2, Kind.GOLD, 40) && e.notes().size() == 9 && e.notes().get(2).kind() == Kind.GOLD, "a note goes in where it belongs");
        ok(!e.toggle(730, 2, Kind.NORMAL, 40) && e.notes().size() == 8, "and out again");
        ok(e.undo() && e.notes().size() == 9 && e.undo() && e.notes().size() == 8 && e.redo() && e.notes().size() == 9, "undo and redo");
        e.stretch(2, 1225); same(e.notes().get(2).length(), 500, "holds");
        same(e.copy(100, 1100), 4, "copy");
        same(e.paste(e.beat(16)), 4, "paste"); same(e.notes().size(), 13, "pasted"); same(e.between(e.beat(16), e.beat(18)).get(2).length(), 500, "holds are pasted too");
        e.mirror(100, 100); ok(e.notes().get(0).lane() == 3, "mirror");
        e.notes().set(1, e.notes().get(1).at(613)); ok(e.align(4) == 1 && Math.abs(e.notes().get(1).time() - 600) < .01, "back onto the grid");
        e.add("mine", false); ok(e.diff.equals("mine") && e.notes().isEmpty() && s.charts.size() == 1, "a new difficulty, and the song itself stays as it was");
        ok(e.done() != null && !e.done().charts.containsKey("mine"), "empty ones aren't saved");
        e.toggle(100, 0, Kind.MINE, 40); e.rename("spiky"); e.cue(new Cue(1000, "flash", "", "FFFFFF", .5, 0)); e.tempo(150, 50);
        Path dir = Files.createTempDirectory("edit"), a = Store.keep(e.done(), null, dir, false);
        Song q = Store.load(a);
        ok(q.charts.get("spiky").parts.get("player").notes.get(0).kind() == Kind.MINE && q.cues.size() == 1 && q.bpmAt(0) == 150, "saved");
        String id = q.id;
        e.song.title = "Other"; e.toggle(600, 1, Kind.NORMAL, 40);
        ok(Store.keep(e.done(), a, dir, true).equals(a) && !Store.load(a).id.equals(id) && Store.folders(dir).size() == 1, "saved over");
        Bundle z = Bundle.open(Store.share(a, dir.resolve("out")));
        ok(dev.rhythmmod.song.imports.Importer.read(z).songs.size() == 1, "a shared song can be imported");
        z.close(); Store.delete(dir);
    }

    static void either() {
        Part p = new Part("main", "P", "piano");
        p.notes.add(new Note(1000, 0, 0, -1)); p.notes.add(new Note(1000, 2, 0, -1)); p.notes.add(new Note(1150, 2, 0, -1)); p.notes.add(new Note(2000, 1, 0, -1)); p.notes.add(new Note(2000, 3, 500, -1)); p.notes.add(new Note(3000, 0, 0, -1)); p.notes.add(new Note(3000, 1, 0, -1));
        Run r = new Run(p);
        r.either();
        ok(!r.echo(0) && r.echo(1) && !r.echo(2) && r.echo(4), "the second of two is the outline");
        ok(r.press(2, 1000) == 1 && r.passed(0) && r.combo == 1 && r.let.equals(List.of(0)), "the outline's key counts too");
        ok(r.press(0, 1010) < 0 && r.combo == 1, "pressing both is fine");
        ok(r.press(2, 1150) == 2, "the note after it still counts");
        r.press(1, 2000);
        ok(r.press(3, 2005) < 0 && !r.held(3), "one of them is enough");
        ok(r.update(4000).equals(List.of(5)) && r.counts[4] == 1 && r.seen == 4, "missing both is one miss " + r.counts[4] + " " + r.seen);
        r = new Run(p);
        r.either();
        r.press(0, 1000);
        r.press(2, 1008);
        ok(r.waiting(2) && r.press(2, 1150) == 2, "the other key doesn't use up the next note");
        r = new Run(p);
        r.press(0, 1000);
        ok(r.waiting(1), "off: both are needed");
    }

    static void special() {
        Part p = new Part("main", "P", "piano");
        p.notes.add(new Note(1000, 0, 0, -1, Kind.MINE)); p.notes.add(new Note(1000, 1, 0, -1)); p.notes.add(new Note(2000, 0, 0, -1, Kind.GOLD)); p.notes.add(new Note(3000, 0, 0, -1, Kind.MINE)); p.notes.add(new Note(3010, 0, 0, -1));
        p.tidy();
        ok(p.notes.size() == 4, "a mine under a note goes away " + p.notes);
        Run r = new Run(p);
        ok(r.press(1, 1000) >= 0 && r.press(0, 900) < 0 && r.ouch == 0, "mines need a near hit");
        r.update(1500);
        ok(r.counts[4] == 0 && r.combo == 1 && r.seen == 1, "leaving a mine alone is right");
        int was = r.score;
        r.press(0, 2000);
        ok(r.score - was == 350 + 1 + 500, "gold pays " + (r.score - was));
        r = new Run(p);
        double h = r.health;
        r.press(0, 1010);
        ok(r.ouch == 1 && r.health < h && r.combo == 0, "a mine hurts");
        d = one(of("sm", "a.sm", "#TITLE:Mine;#MUSIC:a.ogg;#OFFSET:0;#BPMS:0=120;#SAMPLESTART:12.5;#NOTES:\ndance-single:\n:\nHard:\n5:\n0:\n1M00\n0100\n0010\n0001\n;", "a.ogg", "x"));
        if (d != null) { ok(notes(d, "hard", "main").stream().filter(n -> n.kind() == Kind.MINE).count() == 1, "stepmania mines"); ok(d.song.previewAt() < d.song.length, "a preview past the end is ignored"); same(d.song.preview, 12500, "stepmania preview"); }
        d = one(of("ch", "notes.chart", "[Song]\n{\n  Resolution = 192\n}\n[SyncTrack]\n{\n  0 = B 120000\n}\n[Events]\n{\n  768 = E \"section Big_Solo\"\n}\n[ExpertSingle]\n{\n  0 = N 0 0\n  192 = S 2 200\n  192 = N 1 0\n  384 = N 2 0\n  768 = N 3 0\n}\n", "song.ogg", "x"));
        if (d != null) { ok(notes(d, "expert", "guitar").stream().map(n -> n.kind().name()).toList().toString().equals("[NORMAL, GOLD, GOLD, NORMAL]"), "star power " + notes(d, "expert", "guitar")); ok(cues(d.song).contains("2000 section Big Solo"), "sections " + cues(d.song)); }
        // twists
        Song s = new Song();
        s.title = "T"; s.timing.add(new double[]{0, 120});
        Part q = new Part("player", "P", "piano");
        for (int i = 0; i < 200; i++) q.notes.add(new Note(i * 500, i % 4, i % 10 == 0 ? 400 : 0, -1));
        Chart c = new Chart(); c.add(q); s.charts.put("hard", c); s.tidy();
        java.util.function.Function<String, List<Note>> t = k -> Twists.apply(s, java.util.Set.of(k), true).charts.get("hard").parts.get("player").notes;
        ok(t.apply("mirror").get(1).lane() == 2 && s.charts.get("hard").parts.get("player").notes.get(1).lane() == 1, "mirror, and the song itself stays as it was");
        ok(t.apply("mines").stream().anyMatch(n -> n.kind() == Kind.MINE) && t.apply("mines").equals(t.apply("mines")), "the same mines every time");
        ok(t.apply("special").stream().filter(n -> n.kind() != Kind.NORMAL).count() > 15, "special notes");
        Note last = t.apply("backwards").get(0);
        same(last.time(), s.length - 199 * 500, "backwards");
        ok(Twists.apply(s, java.util.Set.of("party"), false).cues.size() > 5 && Twists.apply(s, java.util.Set.of("mirror"), false) == s, "a show for everybody, other notes only alone");
    }
    private static Draft d;

    static void overdrive() {
        Part p = new Part("main", "P", "piano");
        for (int i = 0; i < 100; i++) p.notes.add(new Note(i * 200, i % 4, 0, -1));
        Run r = new Run(p);
        for (int i = 0; i < 30; i++) r.hit(i, Run.Judge.SICK);
        ok(!r.boost(6000), "no overdrive before it's half full");
        for (int i = 30; i < 50; i++) r.hit(i, Run.Judge.SICK);
        ok(r.energy >= .5 && r.boost(9990) && r.energy == 0 && !r.boost(9995), "overdrive starts once");
        int was = r.score;
        r.hit(50, Run.Judge.SICK);
        ok(r.score - was == 2 * (350 + 50) && r.energy == 0, "everything counts double: " + (r.score - was));
        ok(r.boosting(12000) && !r.boosting(9990 + 16000), "and it ends");
    }


    static void games() throws Exception {
        Draft d = one(of("Mai", "maidata.txt", "&title=Round\n&artist=Z\n&first=1\n&lv_4=12\n&inote_4=(120){4}1,2/6,,4h[4:2],\n{8}8-1[4:1],7,\n||note\nE\n&inote_5=(120){4}18,E\n", "track.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "expert", "main"); ok(d.song.title.equals("Round") && n.size() == 6, "simai " + n); same(n.get(0).time(), 1000, "simai offset"); same(n.get(3).time(), 2500, "simai time"); same(n.get(3).length(), 1000, "simai hold"); same(n.get(5).time(), 3250, "simai split"); ok(n.get(0).lane() == 2 && d.song.charts.size() == 2, "simai ring"); }
        d = one(of("c", "music/0001_03.c2s", "VERSION\t1.08\nRESOLUTION\t384\nBPM\t0\t0\t120.000\nTAP\t0\t96\t0\t4\nHLD\t1\t0\t12\t4\t192\nSLD\t1\t192\t4\t4\t96\t8\t4\nAIR\t0\t96\t0\t4\tTAP\n", "music/a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "master", "main"); ok(n.size() == 3 && n.get(1).lane() == 3, "c2s " + n); same(n.get(0).time(), 500, "c2s time"); same(n.get(1).length(), 1000, "c2s hold"); }
        d = one(of("m", "a_03.ma2", "BPM\t0\t0\t150\nNMTAP\t0\t96\t0\nNMHLD\t1\t0\t4\t192\n", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "master", "main"); same(n.get(0).time(), 400, "ma2"); same(n.get(1).length(), 800, "ma2 hold"); }
        d = packed("z.cytoidlevel", "level.json", "{\"title\":\"Cy\",\"artist\":\"A\",\"music\":{\"path\":\"a.ogg\"},\"charts\":[{\"type\":\"hard\",\"path\":\"h.json\"}]}", "h.json", "{\"time_base\":480,\"tempo_list\":[{\"tick\":0,\"value\":500000}],\"page_list\":[{\"start_tick\":0,\"end_tick\":960}],\"note_list\":[{\"id\":0,\"type\":0,\"tick\":480,\"x\":0.1,\"hold_tick\":0},{\"id\":1,\"type\":1,\"tick\":960,\"x\":0.9,\"hold_tick\":480},{\"id\":2,\"type\":4,\"tick\":1000,\"x\":0.5}]}", "a.ogg", "x");
        if (d != null) { List<Note> n = notes(d, "hard", "main"); ok(d.song.title.equals("Cy") && n.size() == 2 && n.get(1).lane() == 3 && !d.song.stems.isEmpty(), "cytoid " + n); same(n.get(0).time(), 500, "cytoid time"); same(n.get(1).length(), 500, "cytoid hold"); }
        d = one(of("k", "a.kson", "{\"meta\":{\"title\":\"K\",\"artist\":\"S\",\"difficulty\":2},\"beat\":{\"bpm\":[[0,120]]},\"audio\":{\"bgm\":{\"filename\":\"a.ogg\",\"offset\":100}},\"note\":{\"bt\":[[240,[480,240]],[],[],[0]],\"fx\":[[[960,480]],[]]}}", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "extended", "main"); ok(n.size() == 4 && n.get(0).lane() == 4, "kson " + n); same(n.get(1).time(), 600, "kson time"); same(n.get(3).length(), 1000, "kson hold"); }
        d = packed("v.synth", "beatmap.meta.bin", "{\"Name\":\"VR\",\"Author\":\"B\",\"AudioName\":\"a.ogg\",\"BPM\":120,\"Track\":{\"Easy\":{},\"Hard\":{\"64\":[{\"Position\":[-0.8,0,20],\"Type\":0,\"Segments\":null}],\"128\":[{\"Position\":[0.8,0,40],\"Type\":1,\"Segments\":[[0,0,45],[0,0,50]]}]}}}", "a.ogg", "x");
        if (d != null) { List<Note> n = notes(d, "hard", "main"); same(n.get(0).time(), 1000, "synth riders"); same(n.get(1).length(), 500, "synth riders rail"); ok(n.get(0).lane() == 0 && n.get(1).lane() == 3, "synth riders lanes"); }
        byte[] mogg = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).putInt(10).putInt(12).putInt(0).put("OggS1234".getBytes()).array();
        d = packed("q.audica", "song.desc", "{\"title\":\"Shoot\",\"artist\":\"H\",\"tempo\":120,\"midiFile\":\"x.mid\"}", "expert.cues", "{\"cues\":[{\"tick\":480,\"tickLength\":120,\"pitch\":1,\"behavior\":0},{\"tick\":960,\"tickLength\":960,\"pitch\":23,\"behavior\":3},{\"tick\":1000,\"pitch\":4,\"behavior\":5}]}", "x.mogg", mogg);
        if (d != null) { List<Note> n = notes(d, "expert", "main"); ok(n.size() == 2 && n.get(1).lane() == 3 && d.song.stems.get(0).file.endsWith(".mogg.ogg"), "audica " + n); same(n.get(1).length(), 1000, "audica hold"); }
        byte[] id = "id".getBytes(), name = "Me - Map".getBytes();
        int head = 10 + 20 + 12 + 1 + 2 + 3 + 80 + 2 + 2 + 2 + 8 + 2 + 2 + 2;
        ByteBuffer s = ByteBuffer.allocate(head + 4 + 8 + 14).order(ByteOrder.LITTLE_ENDIAN);
        s.put("SS+m".getBytes()).putShort((short) 2).putInt(0).put(new byte[20]).putInt(900).putInt(2).putInt(2).put((byte) 3).putShort((short) 0).put((byte) 1).put((byte) 0).put((byte) 0);
        s.putLong(0).putLong(0).putLong(head).putLong(4).putLong(0).putLong(0).putLong(0).putLong(0).putLong(head + 4).putLong(22);
        s.putShort((short) 2).put(id).putShort((short) 8).put(name).putShort((short) 2).put(id).putShort((short) 0);
        s.put("OggS".getBytes()).putInt(500).put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 1).putInt(900).put((byte) 0).put((byte) 1).putFloat(2f).putFloat(0f);
        d = one(of("r", "a.sspm", s.array()));
        if (d != null) { List<Note> n = notes(d, "hard", "main"); ok(d.song.title.equals("Map") && d.song.artist.equals("Me") && n.size() == 2 && n.get(0).lane() == 0 && n.get(1).lane() == 3 && d.song.stems.size() == 1, "rhythia " + n); same(n.get(1).time(), 900, "rhythia time"); }
        d = one(of("de", "Song/song.hard.json", "{\"speed\":9,\"notes\":[{\"$id\":\"1\",\"pos\":-2,\"size\":1,\"_time\":1.5},{\"$id\":\"2\",\"pos\":1.5,\"size\":1,\"_time\":2},{\"$id\":\"3\",\"pos\":4,\"_time\":2.2}],\"links\":[]}", "Song/a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "hard", "main"); ok(n.size() == 2 && n.get(1).lane() == 3, "deemo " + n); same(n.get(0).time(), 1500, "deemo time"); }
        d = one(of("dy", "map_H.xml", "<?xml version=\"1.0\"?><CMap><m_path>Dyna</m_path><m_barPerMin>30</m_barPerMin><m_timeOffset>0</m_timeOffset><m_notes><m_notes><CMapNoteAsset><m_id>0</m_id><m_type>NORMAL</m_type><m_time>1</m_time><m_position>0</m_position><m_width>1</m_width><m_subId>-1</m_subId></CMapNoteAsset><CMapNoteAsset><m_id>1</m_id><m_type>HOLD</m_type><m_time>2</m_time><m_position>4</m_position><m_width>1</m_width><m_subId>2</m_subId></CMapNoteAsset><CMapNoteAsset><m_id>2</m_id><m_type>SUB</m_type><m_time>2.5</m_time><m_position>4</m_position><m_width>1</m_width><m_subId>-1</m_subId></CMapNoteAsset></m_notes></m_notes></CMap>", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "h", "main"); same(n.get(0).time(), 2000, "dynamix"); same(n.get(1).length(), 1000, "dynamix hold"); }
        d = one(of("ba", "band.json", "[{\"type\":\"BPM\",\"beat\":0,\"bpm\":120},{\"type\":\"Single\",\"lane\":6,\"beat\":2},{\"type\":\"Slide\",\"connections\":[{\"lane\":1,\"beat\":4},{\"lane\":3,\"beat\":6}]}]", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "normal", "main"); same(n.get(0).time(), 1000, "bestdori"); same(n.get(1).length(), 1000, "bestdori slide"); ok(n.get(0).lane() == 6 && d.song.charts.get("normal").parts.get("main").lanes == 7, "bestdori lanes"); }
        d = one(of("us", "s.usc", "{\"version\":2,\"usc\":{\"offset\":-0.5,\"objects\":[{\"type\":\"bpm\",\"beat\":0,\"bpm\":120},{\"type\":\"single\",\"beat\":1,\"lane\":-5,\"size\":1},{\"type\":\"slide\",\"connections\":[{\"type\":\"start\",\"beat\":2,\"lane\":4},{\"type\":\"end\",\"beat\":3,\"lane\":0}]}]}}", "a.mp3", "x"));
        if (d != null) { List<Note> n = notes(d, "normal", "main"); same(n.get(0).time(), 1000, "usc"); ok(n.get(0).lane() == 0 && n.get(1).lane() == 5, "usc lanes " + n); }
        d = one(of("ro", "lead.xml", "<?xml version='1.0'?><song version=\"7\"><title>Rock</title><arrangement>Lead</arrangement><artistName>B</artistName><averageTempo>140</averageTempo><levels count=\"2\"><level difficulty=\"0\"><notes count=\"1\"><note time=\"1\" string=\"0\" sustain=\"0\"/></notes></level><level difficulty=\"1\"><notes><note time=\"1.0\" string=\"0\" fret=\"3\" sustain=\"0.5\"/><note time=\"2.0\" string=\"5\" fret=\"3\" sustain=\"0\"/></notes><chords><chord time=\"3\"/></chords></level></levels></song>", "a.ogg", "x"));
        if (d != null) { List<Note> n = notes(d, "lead", "main"); ok(d.song.title.equals("Rock") && n.size() == 4 && n.get(1).lane() == 5, "rocksmith " + n); same(n.get(0).length(), 500, "rocksmith sustain"); }
        o2jam();
        d = packed("w.mdm", "info.json", "{\"name\":\"Dash\"}", "map2.bms", "#TITLE Dash\n#BPM 120\n#WAV01 a.wav\n#00113:01000100\n", "music.ogg", "x");
        ok(d != null && !d.song.stems.isEmpty(), "muse dash has its music");
    }

    private static void o2jam() {
        ByteBuffer b = ByteBuffer.allocate(1000).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(4, 0x006E6A6F).putFloat(16, 120f).putInt(72, 4);
        b.put(108, "Jam".getBytes()).put(236, "o.ojm".getBytes());
        b.putInt(284, 300).putInt(288, 300).putInt(292, 300).position(300);
        b.putInt(0).putShort((short) 9).putShort((short) 1).putShort((short) 1).put((byte) 0).put((byte) 4);
        b.putInt(1).putShort((short) 2).putShort((short) 2).putShort((short) 1).put((byte) 0).put((byte) 0).putInt(0);
        b.putInt(1).putShort((short) 1).putShort((short) 1).putFloat(240);
        b.putInt(2).putShort((short) 8).putShort((short) 2).putShort((short) 1).put((byte) 0).put((byte) 2).putShort((short) 1).put((byte) 0).put((byte) 3);
        b.putInt(296, b.position());
        ByteBuffer m = ByteBuffer.allocate(28 + 2 * 60).order(ByteOrder.LITTLE_ENDIAN);
        m.put("M30\0".getBytes()).putInt(196608).putInt(16).putInt(2).putInt(28).putInt(120).putInt(0);
        for (int i = 0; i < 2; i++) { byte[] s = "OggSabcd".getBytes(); for (int k = 0; k < 8; k++) s[k] ^= "nami".charAt(k % 4); int at = m.position(); m.put(at, "s".getBytes()).putInt(at + 32, 8).putShort(at + 36, (short) (i == 0 ? 0 : 5)).putShort(at + 44, (short) 0).position(at + 52); m.put(s); }
        Bundle x = of("o", "o2ma1.ojn", java.util.Arrays.copyOf(b.array(), b.position()), "o.ojm", m.array());
        Draft d = one(x);
        if (d == null) return;
        List<Note> n = notes(d, "hard", "main");
        ok(d.song.title.equals("Jam") && n.size() == 2 && n.get(1).lane() == 6, "o2jam " + n);
        same(n.get(0).time(), 2000, "o2jam time"); same(n.get(1).time(), 3000, "o2jam tempo"); same(n.get(1).length(), 500, "o2jam hold");
        try { ok(d.clips.size() == 3 && new String(x.bytes(d.clips.get(0).file())).equals("OggSabcd"), "o2jam sounds " + d.clips); } catch (java.io.IOException e) { ok(false, "o2jam sounds " + e); }
    }

    static void sheets() throws Exception {
        Draft d = one(of("u", "a.ust", "[#SETTING]\nTempo=120\nProjectName=Sing\n" + many(20, i -> "[#%04d]\nLength=480\nLyric=%s\nNoteNum=%d\n".formatted(i, i == 5 ? "R" : "la" + i, 60 + i % 5)) + "[#TRACKEND]\n"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Sing") && s.size() == 19 && d.song.lyricAt(100).startsWith("la0 la1"), "utau " + s.size() + d.song.lyricAt(100)); same(s.get(1)[0], 500, "utau time"); }
        d = one(of("x", "a.ustx", "name: Open\nbpm: 100\nresolution: 480\ntempos:\n- position: 0\n  bpm: 150\ntracks:\n- singer: x\nvoice_parts:\n- duration: 9600\n  name: P\n  track_no: 0\n  position: 1920\n  notes:\n" + many(18, i -> "  - position: " + i * 240 + "\n    duration: 240\n    tone: 62\n    lyric: do\n    pitch:\n      data:\n      - {x: -40, y: 0}\n    vibrato: {length: 0, period: 175}\n") + "  curves: []\nwave_parts: []\n"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Open") && s.size() == 18 && s.get(0)[2] == 62, "ustx " + s.size()); same(s.get(1)[0], 1800, "ustx time"); }
        d = one(of("sv", "a.svp", "{\"version\":113,\"time\":{\"tempo\":[{\"position\":0,\"bpm\":120}]},\"library\":[],\"tracks\":[{\"name\":\"Mai\",\"mainRef\":{\"blickOffset\":0},\"mainGroup\":{\"notes\":[" + many(18, i -> (i > 0 ? "," : "") + "{\"onset\":" + 705600000L * i + ",\"duration\":705600000,\"pitch\":64,\"lyrics\":\"hey\"}") + "]},\"groups\":[]}]}"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; same(s.get(3)[0], 1500, "svp time"); ok(d.song.charts.get("expert").parts.get("mai").instrument.equals("microphone"), "svp part"); }
        d = one(of("vs", "a.vsqx", "<?xml version=\"1.0\"?><vsq4 xmlns=\"http://www.yamaha.co.jp/vocaloid/schema/vsq4/\"><masterTrack><seqName><![CDATA[Miku]]></seqName><resolution>480</resolution><preMeasure>1</preMeasure><tempo><t>0</t><v>12000</v></tempo></masterTrack><vsTrack><name>V</name><vsPart><t>1920</t>" + many(18, i -> "<note><t>" + i * 480 + "</t><dur>400</dur><n>67</n><y>a</y></note>") + "</vsPart></vsTrack></vsq4>"));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Miku"), "vsqx title"); same(s.get(2)[0], 1000, "vsqx time"); }
        d = packed("song.vpr", "Project/sequence.json", "{\"version\":{},\"vender\":\"Yamaha Corporation\",\"title\":\"Vp\",\"masterTrack\":{\"tempo\":{\"global\":{\"isEnabled\":false},\"events\":[{\"pos\":0,\"value\":15000}]}},\"tracks\":[{\"name\":\"A\",\"parts\":[{\"pos\":480,\"notes\":[" + many(18, i -> (i > 0 ? "," : "") + "{\"lyric\":\"o\",\"pos\":" + i * 480 + ",\"duration\":480,\"number\":60}") + "]}]}]}");
        if (d != null) same(d.song.synth.get(0).notes.get(1)[0], 800, "vpr time");
        d = one(of("rt", "a.rtttl", "Tune:d=4,o=5,b=120:" + many(9, i -> "8c6,p,d#.,")));
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(s.size() == 18 && s.get(0)[2] == 84 && s.get(1)[2] == 75, "rtttl " + s.size() + " " + s.get(0)[2]); same(s.get(1)[0], 750, "rtttl time"); same(s.get(2)[0], 1500, "rtttl dot"); }

        StringBuilder ns = new StringBuilder(), bs = new StringBuilder(), ids = new StringBuilder();
        for (int i = 0; i < 8; i++) { ids.append(i).append(' '); bs.append("<Beat id=\"" + i + "\"><Rhythm ref=\"0\"/><Notes>" + i + "</Notes></Beat>"); ns.append("<Note id=\"" + i + "\">" + (i == 7 ? "<Tie origin=\"false\" destination=\"true\"/>" : "") + "<Properties><Property name=\"Fret\"><Fret>" + (i == 7 ? 6 : i) + "</Fret></Property><Property name=\"String\"><String>1</String></Property></Properties></Note>"); }
        d = packed("riff.gp", "Content/score.gpif", "<?xml version=\"1.0\"?><GPIF><Score><Title><![CDATA[Riff]]></Title><Artist>G</Artist></Score><MasterTrack><Automations><Automation><Type>Tempo</Type><Bar>0</Bar><Position>0</Position><Value>120 2</Value></Automation></Automations></MasterTrack><Tracks><Track id=\"0\"><Name>Gtr</Name><InstrumentSet><Type>steelGuitar</Type></InstrumentSet><Sounds><Sound><MIDI><Program>29</Program></MIDI></Sound></Sounds><Staves><Staff><Properties><Property name=\"Tuning\"><Pitches>38 45 50 55 59 64</Pitches></Property></Properties></Staff></Staves></Track></Tracks><MasterBars><MasterBar><Time>4/4</Time><Repeat start=\"true\" end=\"false\" count=\"0\"/><Bars>0</Bars></MasterBar><MasterBar><Time>4/4</Time><Repeat start=\"false\" end=\"true\" count=\"2\"/><Bars>0</Bars></MasterBar></MasterBars><Bars><Bar id=\"0\"><Voices>0 -1 -1 -1</Voices></Bar></Bars><Voices><Voice id=\"0\"><Beats>" + ids + "</Beats></Voice></Voices><Beats>" + bs + "</Beats><Notes>" + ns + "</Notes><Rhythms><Rhythm id=\"0\"><NoteValue>Eighth</NoteValue></Rhythm></Rhythms></GPIF>");
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Riff") && s.size() == 28 && s.get(0)[2] == 45, "guitar pro " + s.size() + " " + s.get(0)[2]); same(s.get(1)[0], 250, "guitar pro time"); same(s.get(6)[1], 500, "guitar pro tie"); same(s.get(7)[0], 2000, "guitar pro bar"); }
        String chord = "<Chord><durationType>eighth</durationType><Note><pitch>%d</pitch></Note></Chord>";
        d = packed("s.mscz", "META-INF/container.xml", "<container/>", "s.mscx", "<?xml version=\"1.0\"?><museScore version=\"3.02\"><Score><metaTag name=\"composer\">C</metaTag><metaTag name=\"workTitle\">Muse</metaTag><Part><Staff id=\"1\"/><trackName>Flute</trackName><Instrument><Channel><program value=\"73\"/></Channel></Instrument></Part><Staff id=\"1\"><VBox/><Measure><startRepeat/><voice><TimeSig><sigN>4</sigN><sigD>4</sigD></TimeSig><Tempo><tempo>2</tempo></Tempo>" + many(8, i -> chord.formatted(60 + i)) + "</voice></Measure><Measure><voice><Tuplet><normalNotes>2</normalNotes><actualNotes>3</actualNotes></Tuplet>" + many(3, i -> chord.formatted(72)) + "<endTuplet/><Rest><durationType>half</durationType><dots>1</dots></Rest></voice><endRepeat>2</endRepeat></Measure></Staff></Score></museScore>");
        if (d != null) { List<double[]> s = d.song.synth.get(0).notes; ok(d.song.title.equals("Muse") && d.song.artist.equals("C") && s.size() == 22, "musescore " + s.size()); same(s.get(9)[0], 2166.7, "musescore triplet"); same(s.get(11)[0], 4000, "musescore repeat"); }
    }

    static void tracker() {
        // four channels, one looped sample; a tune at 125 (6 ticks a row = 120 ms)
        ByteBuffer m = ByteBuffer.allocate(1084 + 1024 + 64);
        m.put("chip tune".getBytes());
        m.position(20); m.put("lead".getBytes()); m.putShort(42, (short) 32).put(45, (byte) 64).putShort(46, (short) 0).putShort(48, (short) 32);
        m.put(950, (byte) 1).put(951, (byte) 127);
        m.put(1080, "M.K.".getBytes());
        int[] per = {428, 381, 339, 320, 285, 254, 226, 214};
        for (int r = 0; r < 32; r++) { int at = 1084 + r * 2 * 16, p = per[r % 8]; m.put(at, (byte) (p >> 8)).put(at + 1, (byte) p).put(at + 2, (byte) (0x10 | (r == 31 ? 0xC : 0))).put(at + 3, (byte) (r == 31 ? 0x20 : 0)); }
        for (int i = 0; i < 64; i++) m.put(1084 + 1024 + i, (byte) (i % 32 < 16 ? 90 : -90));
        Bundle b = of("t", "tune.mod", m.array());
        Draft d = one(b);
        if (d == null) return;
        List<Note> n = d.song.charts.get("expert").parts.values().iterator().next().notes;
        ok(d.song.title.equals("chip tune") && n.size() >= 30, "mod notes " + n.size());
        same(n.get(1).time(), 240, "mod time");
        same(d.song.timing.get(0)[1], 125, "mod tempo");
        try { byte[] w = b.bytes(d.song.stems.get(0).file); ok(Math.abs(w.length - 44 - 7680 * 88.2) < 400, "mod length " + w.length); } catch (java.io.IOException e) { ok(false, "mod music " + e); }
    }
    private MoreTests() {}
}
