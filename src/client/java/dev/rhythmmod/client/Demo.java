package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** The check on GitHub: plays by itself and takes pictures. Only with -Drhythmmod.demo=true. */
final class Demo {
    static final boolean ON = System.getProperty("rhythmmod.demo") != null;
    private static final String MODE = System.getProperty("rhythmmod.demo", "");
    private static final Object[][] SHOWS = {{"Block Battle", "hard", "player", "microphone"}, {"First Steps", "expert", "drums", "bongos"}, {"Overtime Groove", "expert", "synth", "tuba"}, {"First Steps", "hard", "guitar", "sitar"}, {"First Steps", "hard", "strings", "laser_harp"}};
    private static int ticks, show = -1, at, waited;

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            // "this world uses experimental settings": yes, that's fine
            if (mc.screen != null && ++waited % 40 == 0) {
                RhythmMod.LOG.info("DEMO waiting at {}", mc.screen.getTitle().getString());
                for (var w : mc.screen.children()) if (w instanceof net.minecraft.client.gui.components.Button b && (b.getMessage().getString().startsWith("I know") || b.getMessage().getString().equals("Proceed") || b.getMessage().getString().equals("Yes"))) { b.onPress(); return; }
            }
            return;
        }
        ticks++;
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
        if (ticks >= 210 && ticks < 210 + 30 * 13) { // every style's preview
            int k = (ticks - 210) / 30;
            if ((ticks - 210) % 30 == 0) { Config.now.style = Styles.Style.values()[k].id; mc.setScreen(new StyleScreen(null)); }
            if ((ticks - 210) % 30 == 28) { shot(mc, "style_" + Config.now.style); Config.now.style = "classic"; }
        }
        if (ticks == 610) next(mc);
        if (show < 0) return;
        at++;
        if (show < SHOWS.length && at < 480) Config.now.style = Styles.Style.values()[(show * 3 + (at > 382 ? 2 : at > 332 ? 1 : 0)) % 13 + (show == 0 && at < 1 ? 1 : 0)].id;
        if (at == 480) Config.now.style = "classic";
        if (at == 420 && Session.me != null) { Session.me.run.energy = Math.max(.6, Session.me.run.energy); Session.boost(); RhythmMod.LOG.info("DEMO overdrive runs {}", Session.me.run.boosting(Session.time())); }
        play();
        if (at == 330 || at == 380 || at == 470) shot(mc, "show" + show + "_" + at);
        if (at == 480) { RhythmMod.LOG.info("DEMO show {} score {} combo {} missed {} time {} on {}", show, Session.me == null ? -1 : Session.me.score, Session.me == null ? -1 : Session.me.combo, Session.me == null ? -1 : Session.me.run.counts[4], Session.time(), Session.on); if (show == SHOWS.length - 1) { Session.sound.seek(Session.song.length - 500); Session.sound.play(); } else next(mc); }
        if (at == 540) shot(mc, "results");
        // a whole FNF week from a zip: song one, its results, on to song two
        if (at == 560) { Config.now.botplay = false; mc.setScreen(null); for (Library.Entry e : Library.all()) if (e.song().title.equals("Zipone")) { RhythmMod.LOG.info("DEMO week {} has {} songs", e.song().pack, Week.of(e.song().pack).size()); Week.start(e, "hard", "player", 1); } }
        if (at == 680 || at == 860) { RhythmMod.LOG.info("DEMO week song {} of {}: {} score {}", Week.place(), Week.size(), Session.song == null ? "?" : Session.song.title, Session.me == null ? -1 : Session.me.score); if (Session.sound != null) { Session.sound.seek(Session.song.length - 500); Session.sound.play(); } }
        if (at == 740) { shot(mc, "week1"); }
        if (at == 745) { if (Week.next() == null) RhythmMod.LOG.error("DEMO week has no next song"); else { for (var w : mc.screen.children()) if (w instanceof net.minecraft.client.gui.components.AbstractWidget b && b.getMessage().getString().startsWith("Next: ")) { b.onClick(b.getX() + 2, b.getY() + 2); break; } } }
        if (at == 920) shot(mc, "week2");
        if (at == 940) { RhythmMod.LOG.info("DEMO week total {}", Week.total); mc.setScreen(null); lazy = true; Tutorial.start(); }
        if (at == 1040) shot(mc, "tutorial1");
        if (lazy && Tutorial.again > 0) { lazy = false; RhythmMod.LOG.info("DEMO tutorial goes back when notes are missed"); shot(mc, "tutorial2"); }
        if (at > 940 && Tutorial.on() && Session.on && Session.time() > 66_300 && Session.time() < 80_000 && !late) { late = true; shot(mc, "tutorial3"); }
        if (late && !star && Tutorial.on() && Session.time() > 93_650) { star = true; RhythmMod.LOG.info("DEMO tutorial lanes {} missed {}", Session.me.part.lanes, Session.me.run.counts[4]); shot(mc, "tutorial5"); }
        if (at > 1000 && !Tutorial.on()) { if (done++ == 10) shot(mc, "tutorial4"); if (done == 20) { RhythmMod.LOG.info("DEMO tutorial ended on {}", mc.screen == null ? "nothing" : mc.screen.getTitle().getString()); RhythmMod.LOG.info("DEMO finished"); mc.stop(); } }
    }
    private static boolean lazy, late, star;
    private static int done;
    private static void press(Minecraft mc, String name) { for (var w : java.util.List.copyOf(mc.screen.children())) if (w instanceof net.minecraft.client.gui.components.AbstractWidget b && b.getMessage().getString().equals(name)) { b.onClick(b.getX() + 2, b.getY() + 2); return; } RhythmMod.LOG.error("DEMO no button {}", name); }
    private static void play() {
        if (lazy) return;
        if (Session.on && Session.me != null && Session.sound != null) {
            // hit everything, a bit sloppily
            double t = Session.time();
            var n = Session.me.run.notes;
            for (int i = Session.me.run.first(); i < n.size() && n.get(i).time() < t + 25; i++) if (Session.me.run.waiting(i) && (i * 7919 % 97) > 2) { Session.press(n.get(i).lane()); }
            for (int l = 0; l < Session.me.part.lanes; l++) if (Session.me.down[l] != 0 && !Session.me.run.held(l) && System.nanoTime() - Session.me.down[l] > 60_000_000) Session.release(l);
        }
    }

    /** Two real players on a server: one starts a battle with a song the other doesn't have. */
    private static void duo(Minecraft mc) {
        boolean host = MODE.equals("host");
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
        for (int i = 0; i < 3; i++) if (show < i && t > 6000 + i * 4000) { show = i; shot(mc, MODE + i); StringBuilder s = new StringBuilder(); Session.players.values().forEach(p -> s.append(p.name).append(p.me ? " (me) " : " ").append(p.score).append(" combo ").append(p.combo).append("; ")); RhythmMod.LOG.info("DEMO at {}: {}", (int) t, s); if (i == 2) { Session.sound.seek(Session.song.length - 300); Session.sound.play(); } }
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
        Config.now.botplay = show == 3;
        Config.now.tilt = show == 3;
        Config.now.skin = show == 3 ? "gem" : "arrow";
        for (Library.Entry e : Library.all()) if (e.song().title.equals(SHOWS[show][0])) { Session.playSolo(e, (String) SHOWS[show][1], (String) SHOWS[show][2], (String) SHOWS[show][3], 1, false, null); return; }
        RhythmMod.LOG.error("DEMO song missing");
    }
    private static void shot(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {}); }
    private Demo() {}
}
