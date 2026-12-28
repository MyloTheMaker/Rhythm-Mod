package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** The check on GitHub: plays by itself and takes pictures. Only with -Drhythmmod.demo=true. */
final class Demo {
    static final boolean ON = System.getProperty("rhythmmod.demo") != null;
    private static final String MODE = System.getProperty("rhythmmod.demo", "");
    private static final Object[][] SHOWS = {{"Block Battle", "hard", "player", "microphone"}, {"First Steps", "expert", "drums", "drum_kit"}, {"Overtime Groove", "expert", "synth", "keytar"}, {"First Steps", "hard", "guitar", "electric_guitar"}, {"First Steps", "hard", "strings", "violin"}};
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
        if (ticks == 60) { mc.setScreen(new SongScreen(null, false)); }
        if (ticks == 110) shot(mc, "menu");
        if (ticks == 120) mc.setScreen(new SettingsScreen(null));
        if (ticks == 130) shot(mc, "settings");
        if (ticks == 140) next(mc);
        if (show < 0) return;
        at++;
        play();
        if (at == 330 || at == 380 || at == 470) shot(mc, "show" + show + "_" + at);
        if (at == 480) { RhythmMod.LOG.info("DEMO show {} score {} combo {} missed {} time {} on {}", show, Session.me == null ? -1 : Session.me.score, Session.me == null ? -1 : Session.me.combo, Session.me == null ? -1 : Session.me.run.counts[4], Session.time(), Session.on); if (show == SHOWS.length - 1) { Session.sound.seek(Session.song.length - 500); Session.sound.play(); } else next(mc); }
        if (at == 540) shot(mc, "results");
        if (at == 560) { RhythmMod.LOG.info("DEMO finished"); mc.stop(); }
    }
    private static void play() {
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
    private static int shotLobby;

    private static void next(Minecraft mc) {
        Session.leave();
        mc.setScreen(null);
        show++;
        at = 0;
        Config.now.tilt = show == 3;
        Config.now.skin = show == 3 ? "gem" : "arrow";
        for (Library.Entry e : Library.all()) if (e.song().title.equals(SHOWS[show][0])) { Session.playSolo(e, (String) SHOWS[show][1], (String) SHOWS[show][2], (String) SHOWS[show][3], 1, false, null); return; }
        RhythmMod.LOG.error("DEMO song missing");
    }
    private static void shot(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {}); }
    private Demo() {}
}
