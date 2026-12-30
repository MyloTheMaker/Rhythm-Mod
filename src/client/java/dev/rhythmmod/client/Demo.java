package dev.rhythmmod.client;

import java.util.List;
import dev.rhythmmod.RhythmMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** The check on GitHub: plays by itself and takes pictures. Only with -Drhythmmod.demo=true. */
final class Demo {
    static final boolean ON = System.getProperty("rhythmmod.demo") != null;
    private static final String MODE = System.getProperty("rhythmmod.demo", "");
    private static final Object[][] SHOWS = {{"Block Battle", "hard", "player", "microphone"}, {"First Steps", "expert", "drums", "bongos"}, {"Overtime Groove", "expert", "synth", "tuba"}, {"First Steps", "hard", "guitar", "sitar"}, {"First Steps", "hard", "strings", "laser_harp"}};
    private static int ticks, show = -1, at, waited;

    private static int menu, playing;
    /** The main menu, everything behind it, and a week started from there. */
    private static void title(Minecraft mc) {
        if (menu == 0 && !(mc.screen instanceof EncoreTitle && mc.getOverlay() == null)) { if (++waited % 100 == 0) { RhythmMod.LOG.info("DEMO waiting at {}", mc.screen); if (mc.screen != null && waited == 600) mc.setScreen(null); } return; }
        menu++;
        if (menu == 100 || menu == 107 || menu == 200) { shot(mc, "title" + menu); RhythmMod.LOG.info("DEMO title, theme at {} wanted {}", (int) Theme.time(), Theme.on()); }
        if (menu == 210) { mc.screen.setFocused(mc.screen.children().get(0)); }
        if (menu == 230) shot(mc, "title_weeks");
        if (menu == 232) mc.screen.setFocused(mc.screen.children().get(6));
        if (menu == 250) shot(mc, "title_quit");
        if (menu == 252) mc.options.guiScale().set(3); if (menu == 253) mc.resizeDisplay();
        if (menu == 265) shot(mc, "title_scale3");
        if (menu == 267) { mc.options.guiScale().set(2); mc.resizeDisplay(); }
        if (menu == 270) mc.setScreen(new SettingsScreen(mc.screen));
        if (menu == 280) { shot(mc, "title_settings"); mc.screen.onClose(); }
        if (menu == 285) mc.setScreen(ModsScreen.of(mc.screen));
        if (menu == 295) { shot(mc, "title_mods"); mc.screen.onClose(); }
        if (menu == 300) { EncoreTitle.normal = true; mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen()); }
        if (menu == 330) { shot(mc, "title_normal"); RhythmMod.LOG.info("DEMO normal menu {}", mc.screen.getClass().getSimpleName()); mc.setScreen(new EncoreTitle()); }
        if (menu == 340) { RhythmMod.LOG.info("DEMO back on {}", mc.screen.getClass().getSimpleName()); ((net.minecraft.client.gui.components.AbstractButton) mc.screen.children().get(1)).onPress(); }
        if (menu < 345 || mc.level == null && playing < 100) { if (menu > 2400) { RhythmMod.LOG.error("DEMO stuck at {}", mc.screen); mc.stop(); } return; }
        if (playing == 0 && mc.screen instanceof SongScreen) { playing = 1; RhythmMod.LOG.info("DEMO freeplay from the menu, theme {}", Theme.on()); }
        if (playing > 0 && playing < 30) playing++;
        if (playing == 30) { playing = 31; shot(mc, "stage_freeplay"); Library.Entry e = find("Encore"); RhythmMod.LOG.info("DEMO parts of Encore {}", e.song().charts.get("normal").parts.keySet()); Session.playSolo(e, "normal", "player", "electric_guitar", 1, false, null); }
        if (playing == 31 && Session.on && Session.me != null && Session.sound != null) { play(); if (Session.time() > 14000) { shot(mc, "stage_playing"); playing = 32; } }
        if (playing == 32) { playing = 33; Week.stop(); Session.leave(); mc.setScreen(Stagehand.back()); }
        if (playing >= 33 && playing < 50) playing++;
        if (playing == 34) { Library.Entry e = find("Warm Up"); var k = Stories.of(e); mc.setScreen(new TalkScreen(k, k.before, Stories.folder(e), Highway.CYAN, () -> mc.setScreen(Stagehand.back()))); }
        if (playing == 40 || playing == 43) ((TalkScreen) mc.screen).next();
        if (playing == 48) { shot(mc, "stage_talk"); mc.screen.onClose(); }
        if (playing == 49) { Config.now.delay = 1; SettingsScreen q = new SettingsScreen(null); mc.setScreen(q); for (var w : q.children()) if (w instanceof Ui.Pick k && k.getMessage().getString().startsWith("Sound delay")) { k.step.accept(-1); RhythmMod.LOG.info("DEMO delay 1 down {}", Config.now.delay); Config.now.delay = 1; k.step.accept(1); RhythmMod.LOG.info("DEMO delay 1 up {}", Config.now.delay); k.step.accept(-1); RhythmMod.LOG.info("DEMO delay down again {}", Config.now.delay); } mc.setScreen(Stagehand.back()); }
        if (playing == 50) { RhythmMod.LOG.info("DEMO done playing, on {}", mc.screen); playing = 100; mc.screen.onClose(); }
        if (playing >= 100) playing++;
        if (playing == 180) { shot(mc, "title_again"); RhythmMod.LOG.info("DEMO at the end {} level {} here {} theme {}", mc.screen, mc.level, Stagehand.here, Theme.on()); mc.setScreen(new EncoreTitle()); ((net.minecraft.client.gui.components.AbstractButton) mc.screen.children().get(0)).onPress(); }
        if (playing > 180 && mc.screen instanceof WeekScreen && playing < 1000) { shot(mc, "stage_weeks"); RhythmMod.LOG.info("DEMO weeks from the menu, second visit"); playing = 1000; }
        if (playing == 1010) { RhythmMod.LOG.info("DEMO finished"); mc.stop(); }
        if (playing == 900) { RhythmMod.LOG.error("DEMO stuck at {}", mc.screen); mc.stop(); }
    }
    static void tick(Minecraft mc) {
        if (MODE.equals("title")) { title(mc); return; }
        if (mc.player == null || mc.level == null) {
            // "this world uses experimental settings": yes, that's fine
            if (mc.screen != null && ++waited % 40 == 0) {
                RhythmMod.LOG.info("DEMO waiting at {}", mc.screen.getTitle().getString());
                for (var w : mc.screen.children()) if (w instanceof net.minecraft.client.gui.components.Button b && (b.getMessage().getString().startsWith("I know") || b.getMessage().getString().equals("Proceed") || b.getMessage().getString().equals("Yes"))) { b.onPress(); return; }
            }
            return;
        }
        ticks++;
        if (MODE.equals("level")) { levels(mc); return; }
        if (MODE.equals("wii")) { wii(mc); return; }
        if (MODE.equals("rails") || MODE.equals("aim")) { if (MODE.equals("aim") && stage < 2) stage = 2; rails(mc); return; }
        if (MODE.equals("arcade")) { arcade(mc); return; }
        if (MODE.equals("weeks")) { weeks(mc); return; }
        if (!MODE.equals("true")) { duo(mc); return; }
        if (ticks == 40) { Config.now.met = false; mc.setScreen(new SongScreen(null, false)); }
        if (ticks == 55) shot(mc, "guide");
        if (ticks == 60) { mc.setScreen(new SongScreen(null, false)); }
        if (ticks == 110) shot(mc, "menu");
        if (ticks == 120) mc.setScreen(new SettingsScreen(null));
        if (ticks == 130) shot(mc, "settings");
        if (ticks == 105) for (Library.Entry e : Library.all()) RhythmMod.LOG.info("DEMO has {} | pack {} | {} | charts {}", e.song().title, e.song().pack, e.song().source, e.song().charts.keySet());
        if (ticks == 135) { Config.now.instrument = "electric_guitar"; PoseSet s = PoseSet.of("electric_guitar"); s.style = "rock"; s.change("left", "left_arm", true)[0] = -60; mc.setScreen(new PoseScreen(null)); }
        if (ticks == 165) { shot(mc, "poses"); PoseSet.of("electric_guitar").custom.clear(); PoseSet.of("electric_guitar").style = "classic"; mc.setScreen(new AnimScreen(null, "electric_guitar", 4)); press(mc, "Ideas"); press(mc, "Ideas"); }
        if (ticks == 172) { PoseSet.Move m = PoseSet.of("electric_guitar").moves.get("right"); PoseSet.Move c = m == null ? null : m.copy(); RhythmMod.LOG.info("DEMO animation {} moments, copied {} the same {}", m == null ? -1 : m.keys.size(), c == null ? -1 : c.keys.size(), c != null && java.util.Arrays.equals(c.pack(), m.pack()) && PoseSet.read(PoseSet.of("electric_guitar").tag()).moves.containsKey("right")); press(mc, "Share"); press(mc, "Load"); }
        if (ticks >= 174 && ticks < 190 && (ticks - 174) % 5 == 0) shot(mc, "animate" + (ticks - 174) / 5);
        if (ticks == 192) mc.setScreen(new BrowseScreen(null));
        if (ticks == 205) shot(mc, "browse");
        if (ticks >= 210 && ticks < 210 + 30 * 14) { // every style's preview
            int k = (ticks - 210) / 30;
            if ((ticks - 210) % 30 == 0) { Config.now.style = Styles.Style.values()[k].id; mc.setScreen(new StyleScreen(null)); }
            if ((ticks - 210) % 30 == 28) { shot(mc, "style_" + Config.now.style); Config.now.style = "classic"; }
        }
        if (ticks == 632) menus(mc, "keys", new KeysScreen(null)); if (ticks == 636) press(mc, "Controller");
        if (ticks == 645) { shot(mc, "controller"); mc.setScreen(new TwistScreen(null)); }
        if (ticks == 655) { shot(mc, "twists"); mc.setScreen(new dev.rhythmmod.client.experimental.ExperimentalScreen(null)); }
        if (ticks == 665) { shot(mc, "experimental"); mc.setScreen(new SongScreen(null, false)); ask("pad-menu"); }
        if (ticks == 760) { shot(mc, "pad_menu"); RhythmMod.LOG.info("DEMO controller {} active {} preview plays {}", Pad.controller(), Pad.active(), Preview.on()); }
        if (ticks >= 665 && !Pad.down.equals(had)) { had = new java.util.TreeSet<>(Pad.down); if (!had.isEmpty()) RhythmMod.LOG.info("DEMO pressed {}", had.stream().map(Pad::called).toList()); }
        if (ticks == 765) for (Library.Entry e : Library.all()) if (e.song().title.equals("Glitch in the System")) { Config.now.style = "stage"; mc.setScreen(new PreviewScreen(null, e, "hard", "player", 1)); }
        if (ticks == 830) { shot(mc, "preview"); Config.now.style = "classic"; mc.setScreen(null); }
        if (ticks >= 840 && ticks < 840 + 40 * 8) { // doubles with one key, in the other styles
            int k = (ticks - 840) / 40;
            if ((ticks - 840) % 40 == 0) { Config.now.either = true; Config.now.style = new String[]{"rock", "circles", "keys", "tiles", "ring", "sheet", "drum", "targets"}[k]; for (Library.Entry e : Library.all()) if (e.song().title.equals("First Steps")) mc.setScreen(new PreviewScreen(null, e, "hard", "guitar", 1)); }
            if ((ticks - 840) % 40 == 36) shot(mc, "either_" + Config.now.style);
        }
        if (ticks == 1165) { Config.now.either = false; Config.now.style = "classic"; next(mc); }
        if (show < 0) return;
        at++;
        if (show == 3 && at < 480) Config.now.style = at > 382 ? "blocks" : at > 332 ? "stage" : "classic";
        else if (show < SHOWS.length && at < 480) Config.now.style = Styles.Style.values()[(show * 3 + (at > 382 ? 2 : at > 332 ? 1 : 0)) % Styles.Style.values().length + (show == 0 && at < 1 ? 1 : 0)].id;
        if (at == 480) Config.now.style = "classic";
        if (at == 420 && Session.me != null) { Session.me.run.energy = Math.max(.6, Session.me.run.energy); Session.boost(); RhythmMod.LOG.info("DEMO overdrive runs {}", Session.me.run.boosting(Session.time())); }
        play();
        if (at == 330 || at == 380 || at == 470) shot(mc, "show" + show + "_" + at);
        if (at == 480) { RhythmMod.LOG.info("DEMO show {} score {} combo {} missed {} time {} on {}", show, Session.me == null ? -1 : Session.me.score, Session.me == null ? -1 : Session.me.combo, Session.me == null ? -1 : Session.me.run.counts[4], Session.time(), Session.on); if (show == SHOWS.length - 1) { Session.sound.seek(Session.song.length - 500); Session.sound.play(); } else next(mc); }
        if (at == 540) shot(mc, "results");
        // a whole FNF week from a zip: song one, its results, on to song two
        if (at == 560) { Config.now.botplay = false; mc.setScreen(null); for (Library.Entry e : Library.all()) if (e.song().title.equals("Zipone")) { RhythmMod.LOG.info("DEMO week {} has {} songs", e.song().pack, Week.of(e.song().pack).size()); Week.start(e, "hard", "player", 1); } }
        if (at == 676) { shot(mc, "week_play"); RhythmMod.LOG.info("DEMO events in the mod's song: {} pictures {}", Session.song == null ? -1 : Session.song.cues, Session.PICTURES); }
        if (at == 680 || at == 860) { RhythmMod.LOG.info("DEMO week song {} of {}: {} score {}", Week.place(), Week.size(), Session.song == null ? "?" : Session.song.title, Session.me == null ? -1 : Session.me.score); if (Session.sound != null) { Session.sound.seek(Session.song.length - 500); Session.sound.play(); } }
        if (at == 740) { shot(mc, "week1"); }
        if (at == 745) { if (Week.next() == null) RhythmMod.LOG.error("DEMO week has no next song"); else { for (var w : mc.screen.children()) if (w instanceof net.minecraft.client.gui.components.AbstractWidget b && b.getMessage().getString().startsWith("Next: ")) { b.onClick(b.getX() + 2, b.getY() + 2); break; } } }
        if (at == 920) shot(mc, "week2");
        if (at == 940) { RhythmMod.LOG.info("DEMO week total {}", Week.total); mc.setScreen(null); gimmicks(mc); }
        if (twisted >= 0) { gimmicks(mc); return; }
        if (at == 1040) shot(mc, "tutorial1");
        if (lazy && Tutorial.again > 0) { lazy = false; RhythmMod.LOG.info("DEMO tutorial goes back when notes are missed"); shot(mc, "tutorial2"); }
        if (at > 940 && Tutorial.on() && Session.on && Session.time() > 66_300 && Session.time() < 80_000 && !late) { late = true; shot(mc, "tutorial3"); }
        if (late && !star && Tutorial.on() && Session.time() > 93_650) { star = true; RhythmMod.LOG.info("DEMO tutorial lanes {} missed {}", Session.me.part.lanes, Session.me.run.counts[4]); shot(mc, "tutorial5"); }
        if (at > 1000 && !Tutorial.on()) { if (done++ == 10) shot(mc, "tutorial4"); if (done == 20) { RhythmMod.LOG.info("DEMO tutorial ended on {}", mc.screen == null ? "nothing" : mc.screen.getTitle().getString()); RhythmMod.LOG.info("DEMO finished"); mc.stop(); } }
    }
    private static java.util.TreeSet<Integer> had = new java.util.TreeSet<>();
    private static void menus(Minecraft mc, String name, net.minecraft.client.gui.screens.Screen s) { mc.setScreen(s); }
    /** tells the made-up controller to press something */
    private static void ask(String f) { try { java.nio.file.Files.createFile(mc().gameDirectory.toPath().resolve(f)); } catch (java.io.IOException e) { RhythmMod.LOG.warn("DEMO {}", e.toString()); } }
    private static Minecraft mc() { return Minecraft.getInstance(); }

    /** The song that does everything a song can do, then a song with twists, then the tutorial. */
    private static int twisted = -1;
    private static final double[] LOOK = {6000, 18500, 26500, 38500, 47500, 51500, 58500, 65500, 74200, 77500};
    private static final String[] WITH = {"classic", "classic", "stage", "classic", "dance", "classic", "orbit", "orbit", "stage", "rock"};
    private static int look;
    private static void gimmicks(Minecraft mc) {
        if (twisted < 0) { for (Library.Entry e : Library.all()) if (e.song().title.equals("Glitch in the System")) Session.playSolo(e, "hard", "player", "keytar", 1, false, null); twisted = 0; look = 0; return; }
        twisted++;
        if (twisted < 100000 && Session.on && Session.me != null) {
            if (!Session.auto) Session.auto(true);
            double t = Session.time();
            if (look < LOOK.length) {
                Config.now.style = WITH[look];
                if (t > LOOK[look] - 1500 && t > 60000 && Session.me.run.energy >= .5) Session.boost();
                if (t >= LOOK[look]) { shot(mc, "gimmick" + look); RhythmMod.LOG.info("DEMO gimmick {} singer {} ouch {} missed {} pictures {}", look, Session.players.values().stream().map(p -> p.singer).toList(), Session.me.run.ouch, Session.me.run.counts[4], Session.PICTURES.size()); look++; }
                return;
            }
            // on to the twists
            twisted = 100000; look = 0;
            Config.now.twists.addAll(java.util.List.of("backwards", "mines", "special", "wobble", "party"));
            Config.now.style = "orbit";
            Session.leave(); mc.setScreen(null);
            for (Library.Entry e : Library.all()) if (e.song().title.equals("Overtime Groove")) Session.playSolo(e, "hard", "synth", "synth_stack", 1, false, null);
            return;
        }
        if (twisted == 100160 || twisted == 100230) { shot(mc, "twist" + (twisted - 100000)); RhythmMod.LOG.info("DEMO twisted {} notes {} mines {} score {}", Config.now.twists, Session.me == null ? -1 : Session.me.run.notes.size(), Session.me == null ? -1 : Session.me.run.notes.stream().filter(n -> n.kind().avoid()).count(), Session.me == null ? -1 : Session.me.score); }
        if (twisted == 100170) { Session.auto(false); ask("pad-play"); }
        if (twisted > 100170 && twisted < 100330 && !Pad.down.equals(had)) { had = new java.util.TreeSet<>(Pad.down); if (!had.isEmpty() && Session.me != null) { StringBuilder s = new StringBuilder(); for (int l = 0; l < Session.me.part.lanes; l++) if (Session.me.down[l] != 0) s.append(l).append(' '); RhythmMod.LOG.info("DEMO playing with {} lanes down {}", had.stream().map(Pad::called).toList(), s); } }
        if (twisted == 100330) { shot(mc, "pad_pause"); Config.now.twists.clear(); Config.now.style = "classic"; Session.leave(); mc.setScreen(null); }
        if (twisted == 100345) { twisted = -1; at = 941; lazy = true; Pad.keyboard(); Tutorial.start(); }
    }
    private static boolean lazy, late, star;
    private static int done;
    private static void press(Minecraft mc, String name) { for (var w : java.util.List.copyOf(mc.screen.children())) if (w instanceof net.minecraft.client.gui.components.AbstractWidget b && b.getMessage().getString().equals(name)) { b.onClick(b.getX() + 2, b.getY() + 2); return; } RhythmMod.LOG.error("DEMO no button {}", name); }
    private static void play() {
        if (lazy || twisted > 100169) return;
        if (Session.on && Session.me != null && Session.sound != null) {
            // hit everything, a bit sloppily
            double t = Session.time();
            var n = Session.me.run.notes;
            for (int i = Session.me.run.first(); i < n.size() && n.get(i).time() < t + 25; i++) if (Session.me.run.waiting(i) && !n.get(i).kind().avoid() && (i * 7919 % 97) > 2) { Session.press(n.get(i).lane()); }
            for (int l = 0; l < Session.me.part.lanes; l++) if (Session.me.down[l] != 0 && !Session.me.run.held(l) && System.nanoTime() - Session.me.down[l] > 60_000_000) Session.release(l);
        }
    }

    /** The new menus, and a week from the first song to its results. */
    private static void weeks(Minecraft mc) {
        if (ticks == 60) { Config.now.met = true; RhythmMod.openMenu.open(null, null); }
        if (ticks == 90) { shot(mc, "home"); mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0); }
        if (ticks == 130) shot(mc, "weeks1");
        if (ticks == 132 || ticks == 134) mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN, 0, 0);
        if (ticks == 160) { shot(mc, "weeks2"); Config.now.botplay = false; press(mc, "Play the week"); stage = 0; wait = 0; }
        if (ticks < 165) return;
        if (mc.screen instanceof TalkScreen q) {
            if (chat++ == 0) talks++;
            if (chat % 6 == 0) q.next();
            if (chat == 39 || chat == 75) { shot(mc, "talk" + talks + (chat == 39 ? "a" : "b")); RhythmMod.LOG.info("DEMO talk {} health {}", talks, mc.player.getHealth()); }
            return;
        }
        chat = 0;
        if (ticks == 1300 && !Session.on && again == 0 && !(mc.screen instanceof PlayScreen)) { RhythmMod.LOG.error("DEMO the week did not start, screen {}", mc.screen); mc.stop(); return; }
        if (Session.on && Session.me != null && Session.sound != null) {
            double t = Session.time();
            if (!(Session.song.title.equals("Power Cut") && t > 47500 && t < 52500)) play();
            String id = Session.song.title;
            double[] see = switch (id) { case "Power Cut" -> new double[]{12000, 32000, 52000}; case "Follow Me" -> new double[]{18000, 28000, 47000, 66000}; case "Daybreak" -> new double[]{14000, 20000, 33000, 37000, 62000, 78000}; case "Channel Surfing" -> new double[]{14000}; case "Loose Wires" -> new double[]{11500}; case "Glitch in the System" -> new double[]{12000, 34000, 58000}; default -> new double[]{12000}; };
            if (!id.equals(was)) { was = id; look = 0; }
            if (look < see.length && t >= see[look]) { shot(mc, id.toLowerCase().replace(' ', '_') + look); RhythmMod.LOG.info("DEMO {} at {} style {} score {} missed {} ouch {} instrument {}", id, (int) t, Styles.now(), Session.me.score, Session.me.run.counts[4], Session.me.run.ouch, Session.me.instrument); look++; }
            else if (secret == 0 && look == see.length && !Week.waiting() && t < Session.song.length - 1500) { Session.sound.seek(Session.song.length - 800); Session.sound.play(); }
            if (Week.waiting() && wait++ == 20) shot(mc, "next" + Week.place());
            if (!Week.waiting()) wait = 0;
        }
        if (mc.screen instanceof ResultsScreen && ++stage == 30) { shot(mc, "week_results"); RhythmMod.LOG.info("DEMO week {} total {} record {} best {}", Week.name, Week.total, Week.record, Scores.of(Scores.week(Week.name, "normal")) != null); mc.screen.onClose(); }
        if (stage >= 30 && stage < 60 && mc.screen instanceof WeekScreen && ++stage == 60) { shot(mc, "weeks" + (3 + again)); if (again++ == 0) { mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_UP, 0, 0); press(mc, "Play the week"); stage = 0; return; } mc.screen.onClose(); mc.setScreen(new SongScreen(null, false)); }
        if (stage < 60) return;
        if (++stage == 90) { shot(mc, "freeplay"); List<Library.Entry> l = Library.all().stream().filter(e -> e.song().pack.contains("Test Mod")).toList(); RhythmMod.LOG.info("DEMO mod story {}", l.isEmpty() ? "no mod" : Stories.text(l.get(0))); if (l.isEmpty()) { mc.stop(); return; } mod = Week.of(l.get(0).song().pack); mc.setScreen(new StoryScreen(new HomeScreen(null), mod, Highway.PINK)); }
        if (stage == 110) { shot(mc, "story_editor"); mc.setScreen(null); Week.story(mod, mod.get(0).song().pack, "hard"); }
        if (stage == 190) { shot(mc, "mod_playing"); Week.stop(); Session.leave(); mc.setScreen(null); RhythmMod.LOG.info("DEMO finished"); mc.stop(); }
        if (secret > 0) hidden(mc);
    }
    private static int secret, chat, talks;
    private static List<Library.Entry> mod;
    /** The hidden song, found the way a player would. */
    private static void hidden(Minecraft mc) {
        if (secret == 1) { Config.now.effects = 0; RhythmMod.LOG.info("DEMO hidden from freeplay {}", Secret.hidden(find("Identity Crisis").song())); mc.setScreen(new SettingsScreen(null)); }
        if (secret == 10) shot(mc, "secret_settings");
        if (secret == 20) for (String s : new String[]{"?", "Nothing here", "Really", "Please stop", "Last warning"}) press(mc, s);
        if (secret++ < 30) return;
        if (Session.on && Session.me != null && Session.sound != null) {
            double t = Session.time(), beat = 400;
            if (Styles.now() != last) { last = Styles.now(); since = (int) t; RhythmMod.LOG.info("DEMO secret {} at {} missed {} score {}", last, since, Session.me.run.counts[4], Session.me.score); taken = false; }
            if (!taken && t > since + 1400) { taken = true; shot(mc, "secret" + String.format("%02d", shots++)); }
        }
        if (mc.screen instanceof ResultsScreen) { RhythmMod.LOG.info("DEMO secret done, found {}, missed {}", Config.now.found, Session.me.run.counts[4]); RhythmMod.LOG.info("DEMO finished"); mc.stop(); }
    }
    private static Styles.Style last;
    private static int since, shots;
    private static boolean taken;
    private static String was = "";
    private static int again;

    /** A level from A Dance of Fire and Ice with its looks, and the chart editor. */
    private static final double[] SEE = {2600, 5200, 7800, 10800, 13800, 17600, 21000, 24000};
    private static int stage, wait, show5;
    private static Library.Entry find(String t) { for (Library.Entry e : Library.all()) if (e.song().title.equals(t)) return e; return null; }
    /** A made-up Wii Remote (tools/ci/wiimote.py) goes through the menus and plays, with the song on a made-up keyboard. */
    private static void wii(Minecraft mc) {
        if (ticks < 60) return;
        wait++;
        if (!Pad.down.equals(had)) had = new java.util.TreeSet<>(Pad.down);
        var one = dev.rhythmmod.client.devices.Wii.one();
        if (one != null) { String d = one.down().stream().map(Pad::called).toList().toString(); if (!d.equals(wiiSaid)) { wiiSaid = d; if (!d.equals("[]")) RhythmMod.LOG.info("DEMO wii {} {}", one.ext, d); } }
        switch (stage) {
            case 0 -> { if (wait == 1) { Config.now.keyLights = true; dev.rhythmmod.client.devices.KeyLights.set(true); mc.setScreen(new WiiScreen(null)); } if (one != null && wait > 60) { RhythmMod.LOG.info("DEMO wii there: {} battery {}", dev.rhythmmod.client.devices.Wii.title(), one.battery); touch("wii-press"); stage = 1; wait = 0; } else if (wait > 900) { RhythmMod.LOG.error("DEMO no wii remote, denied {}", dev.rhythmmod.client.devices.Wii.denied); mc.stop(); } }
            case 1 -> { if (wait == 40) shot(mc, "wii_screen"); if (wait > 60 && wait < 140 && nunchuk == 0 && dev.rhythmmod.client.devices.Wii.way() == dev.rhythmmod.wii.Remote.Way.NUNCHUK && !one.down().isEmpty()) { nunchuk = 1; shot(mc, "wii_nunchuk"); } if (wait == 150) { mc.setScreen(new KeysScreen(null, 2)); } if (wait == 170) shot(mc, "wii_keys"); if (wait == 175) { mc.setScreen(new SongScreen(null, false)); touch("wii-menu"); } if (wait == 290) { shot(mc, "wii_menu"); RhythmMod.LOG.info("DEMO wii used {} in {}", Pad.wii, mc.screen); mc.setScreen(new dev.rhythmmod.client.experimental.ExperimentalScreen(null)); } if (wait == 300) { shot(mc, "wii_lights"); RhythmMod.LOG.info("DEMO lights: {}", dev.rhythmmod.client.devices.KeyLights.status()); Session.playSolo(find("Little Red Button"), "normal", "player", "marimba", 1, false, null); stage = 2; wait = 0; } }
            case 2 -> {
                if (!Session.on || Session.me == null) { if (wait > 900) { RhythmMod.LOG.error("DEMO wii song never started"); mc.stop(); } return; }
                if (look == 0 && Session.time() > 6000) { look = 1; touch("wii-play"); Session.me.run.energy = 1; }
                if (look == 1 && Session.time() > 10500) { look = 2; shot(mc, "wii_play"); RhythmMod.LOG.info("DEMO wii has {} lanes", Session.me.part.lanes); RhythmMod.LOG.info("DEMO wii pressed lanes {} boosting {}", java.util.Arrays.stream(Session.me.lit).filter(x -> x != 0).count() + " tried " + java.util.Arrays.stream(Session.me.down).filter(x -> x != 0).count(), Session.me.run.boosting(Session.time())); }
                if (look == 2 && Session.time() > 15000) { look = 3; shot(mc, "wii_play2"); RhythmMod.LOG.info("DEMO wii now {} lanes {}", dev.rhythmmod.client.devices.Wii.title(), java.util.Arrays.stream(Session.me.lit).filter(x -> x != 0).count()); Session.leave(); mc.setScreen(null); wait = -20; stage = 3; look = 0; }
            }
            case 3 -> { // the band on its boards: a song made for it, one made for four lanes, and a duel
                String[] n = {"Commercial Break", "Block Battle", "Small Steps", "Block Battle"};
                double[] when = {26000, 30000, 0, 20000};
                if (look == 2) { mc.setScreen(new StyleScreen(null)); if (wait == 90) { shot(mc, "live_pick"); look = 3; wait = 0; } return; }
                if (look == 4) { Config.now.botplay = false; Config.now.style = "classic"; stage = 4; wait = 0; return; }
                if (wait == 1) { Pad.keyboard(); Config.now.botplay = true; Config.now.style = look == 1 ? "live" : look == 3 ? "drum" : "classic"; if (look == 3) Config.now.twists.add("two"); var q = find(n[look]); Session.playSolo(q, "hard", q.song().charts.get("hard").parts.keySet().iterator().next(), "electric_guitar", 1, false, null); }
                if (Session.on && Session.me != null && Session.time() > when[look]) { shot(mc, "live" + look); RhythmMod.LOG.info("DEMO live {} lanes {} score {} missed {} style {}", n[look], Session.me.part.lanes, Session.me.score, Session.me.run.counts[4], Styles.now()); Config.now.twists.clear(); Session.leave(); mc.setScreen(null); look++; wait = -20; Config.now.style = "live"; }
                else if (wait > 1300) { RhythmMod.LOG.error("DEMO live {} never got there", n[look]); mc.stop(); }
            }
            default -> { if (wait == 40) { RhythmMod.LOG.info("DEMO finished"); mc.stop(); } }
        }
    }
    /** The three arcade styles: the menu, their songs, and a battle. */
    private static void arcade(Minecraft mc) {
        if (ticks < 60) return;
        wait++;
        String[] style = {"fight", "rally", "climb"}, songs = {"Winner Stays On", "Love All", "One More Ledge", "Block Battle"};
        double[][] when = {{3500, 9500, 21000, 38000, 1e9}, {5000, 12000, 27000, 45000}, {5000, 14000, 30000, 48000, 1e9}, {9000, 30000}};
        if (stage < 3) {
            if (wait == 1) { Config.now.style = style[stage]; mc.setScreen(new StyleScreen(null)); }
            if (wait == 60) { shot(mc, "arcade_pick" + stage); mc.setScreen(null); stage++; wait = 0; }
        } else if (stage < 7) {
            int n = stage - 3;
            if (wait == 1) { Config.now.botplay = true; Config.now.style = n == 3 ? "fight" : "classic"; Session.playSolo(find(songs[n]), "hard", "player", new String[]{"electric_guitar", "drum_kit", "violin", "microphone"}[n], 1, false, null); }
            if (wait > 2600) { RhythmMod.LOG.error("DEMO arcade {} never got there", songs[n]); mc.stop(); return; }
            if (!Session.on || Session.me == null || Session.sound == null) return;
            var l = Session.me.run.notes;
            double at = look < when[n].length ? when[n][look] : 0;
            if (at == 1e9) at = l.get(l.size() - 1).end() + 1300;
            if (look < when[n].length && Session.time() >= at) {
                shot(mc, "arcade" + n + "_" + look);
                RhythmMod.LOG.info("DEMO arcade {} at {} style {} missed {} score {} fps {}", songs[n], (int) Session.time(), Styles.now(), Session.me.run.counts[4], Session.me.score, mc.getFps());
                if (n == 1 && look == 1) { Session.me.run.energy = 1; Session.boost(); }
                look++;
            } else if (look == when[n].length) { Config.now.botplay = false; Session.leave(); mc.setScreen(null); wait = -20; look = 0; stage++; }
        } else if (wait == 20) { RhythmMod.LOG.info("DEMO finished"); mc.stop(); }
    }

    /** The rail shooter: how it looks everywhere, then somebody aims with a real mouse pointer, then with a made-up remote that has a MotionPlus. */
    private static void rails(Minecraft mc) {
        if (ticks < 60) return;
        wait++;
        String[] songs = {"Mind the Gap", "Tunnel Vision", "End of the Line", "Block Battle"};
        double[][] when = {{3000, 9500, 28000, 36000, 52000}, {6000, 21000, 25500, 47000}, {5000, 12000, 28500, 34000, 46500, 58000}, {9000, 30000}};
        switch (stage) {
            case 0 -> { if (wait == 1) { Config.now.style = "rails"; mc.setScreen(new StyleScreen(null)); } if (wait == 70) shot(mc, "rails_pick"); if (wait == 75) { mc.setScreen(null); stage = 1; wait = 0; show5 = 0; look = 0; } }
            case 1 -> {
                if (wait == 1) { Config.now.botplay = true; Config.now.style = show5 == 3 ? "rails" : "classic"; var q = find(songs[show5]); Session.playSolo(q, "hard", "player", new String[]{"electric_guitar", "saxophone", "keytar", "microphone"}[show5], 1, false, null); }
                if (wait > 1500) { RhythmMod.LOG.error("DEMO rails {} never got there", songs[show5]); mc.stop(); return; }
                if (!Session.on || Session.me == null || Session.sound == null) return;
                if (look < when[show5].length && Session.time() >= when[show5][look]) {
                    shot(mc, "rails" + show5 + "_" + look);
                    RhythmMod.LOG.info("DEMO rails {} at {} style {} missed {} score {} notes {} fps {}", songs[show5], (int) Session.time(), Styles.now(), Session.me.run.counts[4], Session.me.score, Session.me.run.notes.size(), mc.getFps());
                    if (show5 == 2 && look == 3) { Session.me.run.energy = 1; Session.boost(); }
                    look++;
                } else if (look == when[show5].length) { Config.now.botplay = false; Session.leave(); mc.setScreen(null); wait = -20; look = 0; if (++show5 == songs.length) { stage = 2; show5 = 0; } }
            }
            case 2, 3 -> { // 2 = the mouse, 3 = the remote
                if (wait == 1) { touch(stage == 2 ? "rails-mouse" : "wii-rails"); Config.now.style = "classic"; Session.playSolo(find("Mind the Gap"), "normal", "player", "electric_guitar", 1, false, null); }
                if (wait > 1500) { RhythmMod.LOG.error("DEMO nobody could aim"); mc.stop(); return; }
                if (!Session.on || Session.me == null || Session.sound == null) return;
                if (!taken && Session.time() > 2500) { taken = true; shot(mc, "hint" + stage); }
                if (look == 0 && Session.time() > 16000) { look = 1; shot(mc, "aim" + stage); }
                if (Session.time() > 32000) {
                    var o = dev.rhythmmod.client.devices.Wii.one();
                    RhythmMod.LOG.info("DEMO aimed with {}: hits {} combo {} score {} gyro {} shots off {}", Aim.with, java.util.Arrays.toString(Session.me.run.counts), Session.me.run.best, Session.me.score, o != null && o.gyro(), (int) (Session.me.run.offBy / Math.max(1, Session.me.run.offCount)));
                    taken = false; aimAt = null; Session.leave(); mc.setScreen(null); wait = -20; look = 0; stage++;
                }
            }
            default -> { if (wait == 20) { RhythmMod.LOG.info("DEMO finished"); mc.stop(); } }
        }
    }
    private static java.io.Writer aimAt;
    /** Every frame: tells whoever moves the mouse or the remote how far off it is, and when to shoot. */
    static void aiming() {
        if (!MODE.equals("rails") && !MODE.equals("aim") || stage != 2 && stage != 3 || !Session.on || Session.me == null || Session.sound == null || Session.song == null || Styles.now() != Styles.Style.RAILS) return;
        long now = System.nanoTime();
        if (now - toldAt < 25_000_000L) return;
        toldAt = now;
        var run = Session.me.run;
        double t = Session.time();
        double[] e = Session.rails(Session.me).eye(t + 60, Session.ahead);
        boolean fire = false;
        for (int l = 0; l < Session.me.part.lanes; l++) if (run.held(l)) { int i = run.holding(l); e = Session.rails(Session.me).at(i, 0, t + 30); fire = t < run.notes.get(i).end() - 30; }
        for (int i = run.first(); i < run.notes.size() && run.notes.get(i).time() < t + 40; i++) if (run.waiting(i) && !run.notes.get(i).kind().avoid() && run.notes.get(i).time() < t + 25) { fire = !fired; break; }
        fired = fire;
        try {
            if (aimAt == null) aimAt = java.nio.file.Files.newBufferedWriter(mc().gameDirectory.toPath().resolve(stage == 2 ? "aim-mouse" : "aim-wii"));
            double k = stage == 2 ? mc().getWindow().getScreenHeight() / 2.0 : 15;
            aimAt.write(String.format(java.util.Locale.ROOT, "%.2f %.2f %d\n", (e[0] - Aim.x) * k, (e[1] - Aim.y) * k, fire ? 1 : 0));
            aimAt.flush();
        } catch (java.io.IOException x) { RhythmMod.LOG.error("DEMO {}", x.toString()); }
    }
    private static long toldAt;
    private static boolean fired;
    private static String wiiSaid = "";
    private static int nunchuk;
    private static void touch(String f) { try { java.nio.file.Files.writeString(mc().gameDirectory.toPath().resolve(f), ""); } catch (java.io.IOException e) { RhythmMod.LOG.error("DEMO {}", e.toString()); } }
    private static void levels(Minecraft mc) {
        if (ticks < 60) return;
        Library.Entry e = find("Level Check");
        if (e == null) { if (ticks % 100 == 0) RhythmMod.LOG.info("DEMO still waiting for the level"); if (ticks > 1500) mc.stop(); return; }
        wait++;
        switch (stage) {
            case 0 -> { RhythmMod.LOG.info("DEMO level {} scene {} notes {}", e.song().charts.keySet(), e.song().scene, e.song().charts.get("original").parts.get("player").notes.size()); mc.setScreen(new SongScreen(null, false)); stage = 1; wait = 0; }
            case 1 -> { if (wait == 20) shot(mc, "menu"); if (wait == 24) mc.setScreen(new PreviewScreen(null, e, "original", "player", 1)); if (wait == 90) shot(mc, "preview"); if (wait == 95) { Config.now.botplay = true; Session.playSolo(e, "original", "player", "launchpad", 1, false, null); look = 0; stage = 2; wait = 0; } }
            case 2 -> {
                if (wait > 1500) { RhythmMod.LOG.error("DEMO the level never got going"); mc.stop(); return; }
                if (!Session.on || Session.me == null) return;
                if (look < SEE.length && Session.time() >= SEE[look]) { shot(mc, "level" + look); RhythmMod.LOG.info("DEMO level at {} filters {} score {} missed {} scene {}", (int) Session.time(), Scene.used, Session.me.score, Session.me.run.counts[4], Session.scene != null); Scene.used = ""; look++; }
                if (look == SEE.length - 1) Config.now.scene = 1;
                if (look == SEE.length) { Config.now.scene = 2; Config.now.botplay = false; Session.leave(); mc.setScreen(new EditorScreen(null, find("First Steps"), "normal", "piano")); stage = 3; wait = 0; }
            }
            case 3 -> {
                if (!(mc.screen instanceof EditorScreen s)) { if (wait > 60 && !Session.on && Session.song == null) { RhythmMod.LOG.error("DEMO the editor is gone"); mc.stop(); } if (Session.on && Session.me != null) { play(); if (wait == 260) { shot(mc, "editor_try"); RhythmMod.LOG.info("DEMO trying from {} notes left {} score {}", (int) Session.time(), Session.me.run.notes.size() - Session.me.run.first(), Session.me.score); } if (wait == 300) { mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_Q, 0, 0); wait = 1000; } } return; }
                if (wait == 30) shot(mc, "editor");
                if (wait == 35) { int n = s.editing().notes().size(); double x = s.width / 2.0; for (int i = 0; i < 6; i++) { s.mouseClicked(x - 30 + i * 9, s.height * .45 + i * 12, 0); s.mouseDragged(x - 30 + i * 9, s.height * .45 + i * 12 + (i % 2) * 20, 0, 0, 0); s.mouseReleased(x - 30 + i * 9, s.height * .45 + i * 12, 0); } RhythmMod.LOG.info("DEMO editor had {} notes, has {}", n, s.editing().notes().size()); for (int i = 0; i < 8; i++) s.editing().cue(new dev.rhythmmod.song.Cue(s.editing().beat(i * 2 + 1), new String[]{"flash", "spin", "overlay", "text", "singer", "mark", "zoom", "flip"}[i], "", i == 2 ? "rain" : i == 3 ? "Hello" : i == 4 ? "Star" : "", 1, .5)); s.editing().kind(2, dev.rhythmmod.song.Kind.GOLD); s.editing().kind(4, dev.rhythmmod.song.Kind.MINE); }
                if (wait == 45) shot(mc, "editor_notes");
                if (wait == 50) s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_F1, 0, 0);
                if (wait == 56) { shot(mc, "editor_keys"); s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_F1, 0, 0); s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0); }
                if (wait == 100) { shot(mc, "editor_play"); s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0); s.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0); }
                if (wait == 1010) { RhythmMod.LOG.info("DEMO back in the editor with {} notes", s.editing().notes().size()); press(mc, "Save"); }
                if (wait == 1050) { shot(mc, "editor_saved"); Library.Entry q = find("First Steps (my chart)"); RhythmMod.LOG.info("DEMO saved {} with {} events", q != null, q == null ? -1 : q.song().cues.size()); mc.setScreen(new EditorScreen(null, find("Paper Boats"), "normal", "flute")); stage = 5; wait = 0; }
            }
            case 5 -> { // a track out of notes, changed, tried and saved
                if (wait == 40 && mc.screen instanceof EditorScreen s) press(mc, "Make a track...");
                if (!(mc.screen instanceof TrackScreen t)) { if (Session.on && Session.me != null) { play(); if (wait == 420) { shot(mc, "track_try"); RhythmMod.LOG.info("DEMO trying the track from {} scene {} score {}", (int) Session.time(), Session.scene != null, Session.me.score); mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_Q, 0, 0); wait = 1000; } } else if (wait == 1060 && mc.screen instanceof EditorScreen s) { shot(mc, "track_saved"); Library.Entry q = find("Paper Boats (my chart)"); RhythmMod.LOG.info("DEMO track saved {} levels {} scene {}", q != null, q == null ? "" : q.song().charts.keySet(), q != null && Scene.source(q) != null); mc.setScreen(null); show5 = 0; stage = 6; wait = 0; } else if (wait > 1500) { RhythmMod.LOG.error("DEMO the track editor is gone: {}", mc.screen); mc.stop(); } return; }
                int[] ks = {org.lwjgl.glfw.GLFW.GLFW_KEY_W, org.lwjgl.glfw.GLFW.GLFW_KEY_E, org.lwjgl.glfw.GLFW.GLFW_KEY_2, org.lwjgl.glfw.GLFW.GLFW_KEY_2, org.lwjgl.glfw.GLFW.GLFW_KEY_T, org.lwjgl.glfw.GLFW.GLFW_KEY_4, org.lwjgl.glfw.GLFW.GLFW_KEY_TAB, org.lwjgl.glfw.GLFW.GLFW_KEY_1, org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE};
                if (wait == 60) { shot(mc, "track"); RhythmMod.LOG.info("DEMO track of {} tiles", t.road().now.n); for (int k = 0; k < 8; k++) t.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT, 0, 0); }
                if (wait >= 65 && wait < 65 + ks.length) t.keyPressed(ks[wait - 65], 0, 0);
                if (wait == 80) press(mc, "Put it on tile " + t.picked());
                if (wait == 85) { for (var w : t.children()) if (w instanceof Ui.Pick k && k.getMessage().getString().equals("Add")) { k.step.accept(-1); break; } }
                if (wait == 88) press(mc, "Put it on tile " + t.picked());
                if (wait == 95) { shot(mc, "track_changed"); RhythmMod.LOG.info("DEMO now {} tiles, on {} with {} events", t.road().now.n, t.picked(), t.road().events(t.picked()).size()); press(mc, "Tap it"); }
                if (wait > 140 && wait < 260 && wait % 10 == 0) t.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_J, 0, 0);
                if (wait == 200) shot(mc, "track_tap");
                if (wait == 262) { t.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0); RhythmMod.LOG.info("DEMO after tapping {} tiles", t.road().now.n); }
                if (wait == 270) t.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0);
                if (wait == 320) { shot(mc, "track_watch"); t.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0); t.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0); }
                if (wait == 1010) { RhythmMod.LOG.info("DEMO back on the track with {} tiles", t.road().now.n); t.onClose(); press(mc, "Save"); }
            }
            case 7 -> { if (wait > 4 && wait < 34 && wait % 3 == 0 && mc.screen instanceof TalkScreen t) t.next(); if (wait == 60) shot(mc, "week4_talk"); if (wait == 62) { mc.setScreen(new WeekScreen(null)); stage = 8; wait = 0; } }
            case 8 -> { if (wait == 5) for (int k = 0; k < 3; k++) mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN, 0, 0); if (wait == 30) { shot(mc, "week4_menu"); mc.setScreen(new SettingsScreen(null)); stage = 4; wait = 0; } }
            case 6 -> { // the songs of the ADOFAI week
                String[] names = {"Small Steps", "Turn Around", "Out of Orbit"};
                double[][] when = {{12000, 40000, 74000}, {26000, 42000, 58000}, {24000, 38000, 57000, 66000}};
                if (show5 == names.length) { Config.now.botplay = false; Library.Entry b = find("Blank Page"); RhythmMod.LOG.info("DEMO blank page {}", b != null); Library.Entry q = find("Small Steps"); var k = Stories.of(q); mc.setScreen(new TalkScreen(k, k.before, Stories.folder(q), Highway.CYAN, () -> {})); stage = 7; wait = 0; return; }
                if (wait == 1) { Library.Entry q = find(names[show5]); Config.now.botplay = true; look = 0; Session.playSolo(q, "hard", "player", "launchpad", 1, false, null); }
                if (Session.on && Session.me != null) {
                    if (look < when[show5].length && Session.time() >= when[show5][look]) { shot(mc, "week4_" + show5 + look); RhythmMod.LOG.info("DEMO {} at {} filters {} score {} missed {} scene {}", names[show5], (int) Session.time(), Scene.used, Session.me.score, Session.me.run.counts[4], Session.scene != null); Scene.used = ""; look++; }
                    if (look == when[show5].length) { Session.leave(); mc.setScreen(null); show5++; wait = -20; }
                } else if (wait > 400) { RhythmMod.LOG.error("DEMO {} never started", names[show5]); mc.stop(); }
            }
            case 4 -> { if (wait == 8) shot(mc, "settings"); if (wait == 16) { RhythmMod.LOG.info("DEMO finished"); mc.stop(); } }
            default -> { }
        }
    }

    /** Two real players on a server: one starts a battle with a song the other doesn't have. */
    private static void duo(Minecraft mc) {
        boolean host = MODE.equals("host");
        Config.now.either = host;
        if (ticks % 100 == 0 && Session.me != null && Session.me.run.energy >= .5) Session.boost();
        if (Session.results != null && !(mc.screen instanceof ResultsScreen)) return;
        if (Session.results != null) { if (++at == 20) shot(mc, MODE + "_results"); if (at == 60) { RhythmMod.LOG.info("DEMO results {}", Session.results); RhythmMod.LOG.info("DEMO finished"); mc.stop(); } return; }
        if (Session.lobby == null) {
            if (host && ticks == 60) for (Library.Entry e : Library.all()) if (e.song().title.equals("Mp3")) {
                var m = dev.rhythmmod.Msg.of("create").with("mode", "battle").with("hash", e.song().id).with("song", Library.about(e.song())).with("diff", "hard");
                Session.send(m);
            }
            if (!host && ticks > 100 && ticks % 40 == 0) Session.send(dev.rhythmmod.Msg.of("join").with("id", 1));
            return;
        }
        if (!Session.on) {
            if (Session.song != null || ticks % 40 != 0) return;
            var me = Session.mine();
            if (!me.getString("instrument").equals(host ? "electric_guitar" : "saxophone")) { Session.send(dev.rhythmmod.Msg.of("me").with("instrument", host ? "electric_guitar" : "saxophone")); return; }
            if (!host && me.getBoolean("have") && !me.getBoolean("ready")) { RhythmMod.LOG.info("DEMO got the song: {}", Library.get(Session.lobby.getString("hash")) != null); Session.send(dev.rhythmmod.Msg.of("me").with("ready", true)); }
            if (host && Session.members().size() == 2 && Session.members().stream().allMatch(x -> x.getBoolean("have") && (x.getBoolean("ready") || x.getUUID("id").equals(mc.player.getUUID())))) { if (shotLobby++ == 0) shot(mc, "lobby"); else Session.send(dev.rhythmmod.Msg.of("start")); }
            return;
        }
        play();
        double t = Session.time();
        for (int i = 0; i < 3; i++) if (show < i && t > 6000 + i * 4000) { show = i; shot(mc, MODE + i); StringBuilder s = new StringBuilder(); Session.players.values().forEach(p -> s.append(p.name).append(p.me ? " (me) " : " ").append(p.score).append(" combo ").append(p.combo).append(" missed ").append(p.run.counts[4]).append(" let go ").append(java.util.stream.IntStream.range(0, p.run.notes.size()).filter(p.run::passed).count()).append("; ")); RhythmMod.LOG.info("DEMO at {}: {}", (int) t, s); if (i == 2) { Session.sound.seek(Session.song.length - 300); Session.sound.play(); } }
    }
    /** Stand-ins, so the check never bothers the real sites. */
    static Online.Page samples() {
        java.util.List<Online.Item> l = new java.util.ArrayList<>();
        for (int i = 1; i <= 12; i++) { Online.Item x = new Online.Item(); x.id = "" + i; x.title = "Sample song " + i; x.by = "Somebody"; x.info = "2:3" + i % 10 + "   " + i * 10 + " likes"; x.page = "https://example.com"; x.files = java.util.List.of(new Online.FileInfo("sample.zip", "https://example.com/sample.zip", 12_345_678, "A sample")); l.add(x); }
        return new Online.Page(l, true);
    }
    private static int shotLobby;

    private static void next(Minecraft mc) {
        Session.leave();
        mc.setScreen(null);
        show++;
        at = 0;
        Config.now.either = show == 3; // one key for doubles
        Config.now.botplay = show == 3;
        Config.now.tilt = show == 3;
        Config.now.skin = show == 3 ? "gem" : "arrow";
        for (Library.Entry e : Library.all()) if (e.song().title.equals(SHOWS[show][0])) { Session.playSolo(e, (String) SHOWS[show][1], (String) SHOWS[show][2], (String) SHOWS[show][3], 1, false, null); return; }
        RhythmMod.LOG.error("DEMO song missing");
    }
    private static void shot(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {}); }
    private Demo() {}
}
