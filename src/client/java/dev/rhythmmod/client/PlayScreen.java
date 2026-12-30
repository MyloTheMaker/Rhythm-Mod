package dev.rhythmmod.client;

import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** What you see while playing: the notes, the scores and the world behind them. */
public class PlayScreen extends Screen {
    private CameraType view;
    private boolean hidden, entered, paused;
    private long leaveAt;
    private final boolean[] held = new boolean[9], pad = new boolean[9];

    public PlayScreen() { super(Component.literal("Rhythm Mod")); }

    @Override protected void init() {
        if (entered) return;
        entered = true;
        view = minecraft.options.getCameraType();
        hidden = minecraft.options.hideGui;
        if (StageCamera.Vr.on()) return;
        if (Config.now.camera) minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        minecraft.options.hideGui = true;
    }
    @Override public void removed() {
        Aim.stop();
        if (!entered) return;
        minecraft.options.setCameraType(view);
        minecraft.options.hideGui = hidden;
        for (int i = 0; i < 9; i++) if (held[i]) { held[i] = false; Session.release(i); }
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float p) {}
    /** how bright it is when the light runs on playing: every hit adds a bit, and it fades by itself */
    private double power = .75;
    private int lit, hurt;
    private long when;
    private void power(Session.Player me, Session.Player foe) {
        int hits = sum(me) * 2 + (foe == null ? 0 : sum(foe)), bad = me.run.counts[4] + me.run.ouch;
        long now = System.nanoTime();
        double dt = when == 0 ? 0 : Math.min(.1, (now - when) / 1e9);
        if (when != 0 && hits >= lit) power += (hits - lit) * .055;
        if (when != 0 && bad > hurt) power -= (bad - hurt) * .16;
        power = Math.max(0, Math.min(1, power - dt * .17));
        lit = hits; hurt = bad; when = now;
    }
    private static int sum(Session.Player p) { int[] c = p.run.counts; return c[0] + c[1] + c[2] + c[3]; }
    @Override protected void renderBlurredBackground(float p) {}

    /** Where each highway goes, and how big a lane can be there. */
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (Session.song == null) { onClose(); return; }
        boolean ride = ride();
        gamepad();
        if (Session.song == null) return;
        if (ride && Demo.ON) Demo.aiming();
        if (ride) Aim.frame(!paused && !Session.failed && !Session.auto && !Session.loading); else if (Aim.on) Aim.stop();
        if (Session.song == null) return;
        Session.Player me = Session.me;
        double t = Session.time(), beat = Session.song.beatAt(t);
        Show show = Show.at(Session.song, t);
        boolean boost = me.run.boosting(t);
        double since = (System.nanoTime() - Session.boosted) / 1e9;
        show.back(g, width, height, Session.PICTURES, Session.SIZES, beat);
        if (boost) Overdrive.screen(g, width, height, beat, since, me.run.boostLeft(t) * 16 / 8);
        Session.Player foe = null;
        for (Session.Player p : Session.players.values()) if (p.side != me.side && (foe == null || p.part.id.equals("opponent") && !foe.part.id.equals("opponent"))) foe = p;
        // easier levels leave a trace of the notes to go by
        me.veil = show.veil * (Session.diff.equals("easy") ? .55 : Session.diff.equals("normal") ? .82 : 1);
        double dark = Math.max(show.lights, me.twists.contains("power") ? 1 : 0);
        for (Session.Player p : Session.players.values()) { boolean own = p.twists.contains("flip"); p.flip = own ? 1 - show.flip : show.flip; p.wave = Math.max(show.wobble, p.twists.contains("wobble") ? 1 : 0); }
        boolean duel = foe != null, alone = Config.now.center && !duel || !Config.now.camera && !duel;
        double room = duel ? width * .4 : width * .5, lane = Math.min(height / 8.2, Math.min(44, room / (me.part.lanes + .3)));
        double at = alone ? width / 2.0 : duel ? width - me.part.lanes * lane / 2 - 50 : Math.min(width * .73, width - me.part.lanes * lane / 2 - 50);
        Styles.Style style = Styles.now();
        boolean arrows = style == Styles.Style.CLASSIC || style == Styles.Style.DANCE, both = arrows || style.strip || style == Styles.Style.STAGE || style == Styles.Style.ROCK || style == Styles.Style.KEYS || style == Styles.Style.TILES || style == Styles.Style.LIVE;
        double speed = Session.chart.speed * Config.now.speed * show.speed, lean = !arrows && me.flip > .01 ? me.flip * 14 : 0;
        show.tilt += lean;
        if (Session.scene != null) board(g, Styles.Style.ORBIT, me, Session.song, t, speed, Session.rate, 0, 0, width, height, true);
        else if (ride) board(g, Styles.Style.RAILS, me, Session.song, t, speed, Session.rate, 0, 0, width, height, true);
        else if (style.full()) board(g, style, me, Session.song, t, speed, Session.rate, 0, 0, width, height, true);
        else if (show.hud > .02) {
            g.setColor(1, 1, 1, 1);
            boolean live = style == Styles.Style.LIVE && (foe == null || foe.bot && Session.solo); // the bandmates are on the board already
            if (duel && !live) {
                Session.Player f = foe;
                if (both && !arrows) { double move = style.strip ? 0 : show.swap * width * .56; show.board(g, width * .22 + move, height * .5, () -> board(g, style, f, Session.song, t, speed, Session.rate, style.strip ? 0 : 6 + move, style.strip ? height * .2 : height * .1, style.strip ? width : width * .4 + move, style.strip ? height * .42 : height * .84, false)); tag(g, f, width * .22 + move, style.strip ? height * .2 - 10 : height * .1); }
                else { double fl = Math.min(lane * .92, room / (foe.part.lanes + .3)), fx = foe.part.lanes * fl / 2 + 14; fx += (at - fx) * show.swap; double x = fx; show.board(g, x, height * .5, () -> new Highway(f, x, fl, 0, height, Session.song, speed, Session.rate, style == Styles.Style.DANCE).draw(g, t, false)); tag(g, f, x, height * .5 - 40); }
            }
            if (arrows) {
                double home = me.part.lanes * lane / 2 + 14, x = duel ? at + (home - at) * show.swap : at;
                show.board(g, x, height * .5, () -> new Highway(me, x, lane, 0, height, Session.song, speed, Session.rate, style == Styles.Style.DANCE).draw(g, t, true));
                at = x;
            } else if (live) {
                at = width / 2.0;
                show.board(g, at, height * .6, () -> board(g, style, me, Session.song, t, speed, Session.rate, width * .17, height * .37, width * .83, height * .96, true));
            } else {
                boolean open = style == Styles.Style.CIRCLES || style == Styles.Style.TARGETS || style == Styles.Style.ORBIT;
                double l = style.strip ? 0 : duel ? width * .54 : alone ? width * (open ? .1 : .22) : width * (open ? .38 : .48), e = style.strip ? width : alone ? width - l : width - 8;
                double move = duel && !style.strip ? -show.swap * width * .5 : 0, a = l + move, b = e + move;
                at = (a + b) / 2;
                show.board(g, at, height * .5, () -> board(g, style, me, Session.song, t, speed, Session.rate, a, style.strip ? height * (duel ? .52 : .54) : 8, b, style.strip ? height * (duel ? .76 : .86) : height * (duel ? .84 : .97), true));
            }
        }
        boolean full = ride || Session.scene == null && style.full();
        if (full) at = width / 2.0;
        if (me.twists.contains("dark")) Show.light(g, at, arrows ? (Config.now.down ? height * .68 : height * .32) : height * .62, height * .3, .97, width, height);
        if (dark > .01) {
            power(me, foe);
            double k = power * power * (3 - 2 * power), flick = power < .3 ? .9 + .1 * Math.sin(System.nanoTime() / 4e7) * Math.sin(System.nanoTime() / 9e7) : 1;
            double aim = style.strip ? .6 : arrows ? (Config.now.down ? .74 : .26) : .62;
            Show.light(g, at, height * (aim + (.5 - aim) * k), height * (.34 + 1.15 * k) * flick, .95 * dark * (1 - k * k * .85), width, height);
        } else { power = .75; lit = hurt = 0; when = 0; }
        bars(g, me, foe, show);
        if (Week.waiting()) { // on to the next one
            Library.Entry n = Week.next();
            g.fillGradient(0, height / 3, width, height * 2 / 3, 0xC0100E1A, 0xC0100E1A);
            Overdrive.big(g, "Next: " + (n == null ? "" : n.song().title), width / 2.0, height * .46, 2.6, 0xFFFFFFFF, 0x3A1440);
            Overdrive.big(g, "Song " + (Week.place() + 1) + " of " + Week.size() + "     " + String.format("%,d", Week.total) + " so far", width / 2.0, height * .57, 1.1, 0xFFFFD34A, 0x2A1A00);
        }
        if (!full) tag(g, me, at, arrows ? height * .5 - 40 : style.strip ? height * .4 : height * .24);
        if (boost && !Tutorial.on()) Overdrive.name(g, width, height, since);
        show.front(g, width, height);
        if (Session.auto) Highway.text(g, "BOTPLAY", at, arrows ? height * .5 - 58 : style == Styles.Style.FIGHT && full ? height * (duel ? .28 : .17) : full && duel ? 44 : 18, 1.5, (int) (150 + 100 * Math.sin(System.currentTimeMillis() / 350.0)) << 24 | 0xFFFFFF);
        if (Tutorial.on() && Session.on) Tutorial.draw(g, width, height, t);
        String l = Session.song.lyricAt(t);
        if (!l.isEmpty()) { int w = font.width(l), y = height - (duel ? 44 : 34), x = duel || Config.now.center ? width / 2 : (int) (width * .3); g.fill(x - w / 2 - 6, y - 4, x + w / 2 + 6, y + 12, 0xA0000000); g.drawCenteredString(font, l, x, y, 0xFFFFFFFF); }
        if (Session.loading) Highway.text(g, "Loading the song...", width / 2.0, height / 2.0, 1.5, 0xFFFFFFFF);
        else if (!Session.on) Highway.text(g, "Waiting for the others...", width / 2.0, height / 2.0, 1.5, 0xFFFFFFFF);
        else if (t < 0) {
            int n = (int) Math.ceil(-t / (750 * Session.rate));
            if (n <= 3) Highway.text(g, n <= 0 ? "GO!" : String.valueOf(n), width / 2.0, height * .42, 4 + 2 * ((-t / (750 * Session.rate)) % 1), 0xFFFFFFFF);
            Highway.text(g, Session.song.title, width / 2.0, height * .2, 1.8, 0xFFFFFFFF);
        } else if (t < 200 && t >= 0) Highway.text(g, "GO!", width / 2.0, height * .42, 5, 0xFFFFFFFF);
        if (Session.failed) {
            g.fill(0, 0, width, height, 0x90300010);
            Highway.text(g, "Out of energy!", width / 2.0, height * .4, 3, 0xFFFF6A6A);
            Highway.text(g, Session.solo ? Pad.active() ? Pad.button(Pad.Y) + " to try again, " + Pad.button(Pad.B) + " to leave" : "R to try again, Esc to leave" : "Cheer for the others!", width / 2.0, height * .55, 1.2, 0xFFFFFFFF);
        } else if (paused) {
            g.fill(0, 0, width, height, 0xA0000008);
            Highway.text(g, "Paused", width / 2.0, height * .36, 3, 0xFFFFFFFF);
            Highway.text(g, Pad.active() ? Pad.button(Pad.START) + " to go on   " + Pad.button(Pad.Y) + " to restart   " + Pad.button(Pad.B) + " to leave" : "Esc to go on   R to restart   Q to leave", width / 2.0, height * .52, 1.2, 0xFFDDDDEE);
            if (!Tutorial.on()) Highway.text(g, (Pad.active() ? Pad.button(Pad.X) : "B") + ": botplay is " + (Session.auto ? "on" : "off"), width / 2.0, height * .6, 1.2, Session.auto ? 0xFF000000 | Highway.LIME : 0xFFDDDDEE);
        } else if (System.currentTimeMillis() < leaveAt) Highway.text(g, Pad.active() ? "Press " + Pad.button(Pad.START) + " again to leave the song" : "Press Esc again to leave the song", width / 2.0, height * .3, 1.2, 0xFFFFFFFF);
    }

    /** Somebody's notes in the style that was picked, in a box. */
    static void board(GuiGraphics g, Styles.Style s, Session.Player p, dev.rhythmmod.song.Song song, double t, double speed, double rate, double x0, double y0, double x1, double y1, boolean mine) {
        if (s == Styles.Style.CLASSIC || s == Styles.Style.DANCE) { double w = Math.min((y1 - y0) / 7, Math.min(40, (x1 - x0) / (p.part.lanes + .3))); new Highway(p, (x0 + x1) / 2, w, (int) y0, (int) y1, song, speed, rate, s == Styles.Style.DANCE).draw(g, t, mine); }
        else Styles.draw(g, s, p, song, t, speed, rate, x0, y0, x1, y1, mine);
    }
    /** Who's singing, when the song gave the part to somebody else. */
    private void tag(GuiGraphics g, Session.Player p, double x, double y) {
        double age = (System.nanoTime() - p.singerAt) / 1e9;
        if (p.singer.isEmpty() || Tutorial.on() || age > 2.6) return;
        int c = Session.colorOf(p.singer);
        double a = Math.min(1, (2.6 - age) / .5);
        Glow.begin(g); Glow.spot(x, y, 70, 16, c, .7 * a * (1 + Math.exp(-age * 4))); Glow.end();
        Overdrive.big(g, p.singer, x, y, 1.5 + 1.2 * Math.exp(-age * 9), (int) (a * 255) << 24 | 0xFFFFFF, Highway.tint(c, .3f));
    }

    private void bars(GuiGraphics g, Session.Player me, Session.Player foe, Show show) {
        if (foe != null) { // tug of war
            long a = 0, b = 0;
            int na = 0, nb = 0;
            for (Session.Player p : Session.players.values()) if (p.side == me.side) { a += p.score; na++; } else { b += p.score; nb++; }
            double x = a / (double) Math.max(1, na), y = b / (double) Math.max(1, nb), share = foe.bot ? me.health : x + y < 1 ? .5 : .5 + Math.max(-.5, Math.min(.5, (x - y) / Math.max(4000, (x + y) * .35)));
            int w = (int) (width * .4), l = (width - w) / 2, top = Config.now.down || ride() || Session.scene == null && Styles.now().full() ? 14 : height - 22, cut = l + (int) (w * (1 - share));
            g.fill(l - 2, top - 2, l + w + 2, top + 9, 0xFF0B0A14);
            g.fillGradient(l, top, cut, top + 7, 0xFFFF8A7A, 0xFFC92A3A);
            g.fillGradient(cut, top, l + w, top + 7, 0xFFB6FF8A, 0xFF3FB03A);
            Glow.begin(g); Glow.spot(cut, top + 3.5, 26, 14, 0xFFFFFF, .75); Glow.end();
            g.fill(cut - 1, top - 4, cut + 1, top + 11, 0xFFFFFFFF);
            g.drawString(font, String.format("%,d", (int) y), l, top + 11, 0xFFFFC0C0);
            String s = String.format("%,d  %.1f%%  %d missed", me.score, me.acc * 100, me.run.counts[4]);
            g.drawString(font, s, l + w - font.width(s), top + 11, 0xFFE6FFE0);
        } else {
            Ui.panel(g, 8, 8, 132, 50);
            g.fill(8, 8, 11, 58, 0xFF000000 | Highway.PINK);
            g.pose().pushPose(); g.pose().translate(18, 14, 0); g.pose().scale(1.7f, 1.7f, 1); g.drawString(font, String.format("%,d", me.score), 0, 0, 0xFFFFFFFF, true); g.pose().popPose();
            Overdrive.big(g, me.run.grade(), 124, 21, 1.7, 0xFFFFD34A, 0x4A2A00);
            g.drawString(font, String.format("%.1f%%", me.acc * 100), 18, 32, 0xFFD8D8E8, false);
            String miss = me.run.counts[4] + " missed";
            g.drawString(font, miss, 134 - font.width(miss), 32, me.run.counts[4] == 0 ? 0xFF000000 | Highway.LIME : 0xFFA9A4C8, false);
            health(g, 18, 46, 116, me.health);
        }
        // the rest of the band
        int y = foe != null ? 30 : 68;
        if (Session.players.size() > (foe != null ? 2 : 1)) {
            List<Session.Player> l = Session.players.values().stream().sorted((a, b) -> b.score - a.score).toList();
            for (Session.Player p : l) {
                int x = foe == null ? 12 : width / 2 - 55, c = foe == null ? 0xFFFFFFFF : p.side == me.side ? 0xFFC8FFB8 : 0xFFFFB8B8;
                g.fill(x - 3, y - 2, x + 113, y + 10, p.me ? 0xA0303050 : 0x70000010);
                g.drawString(font, font.plainSubstrByWidth(p.name, 60), x, y, c);
                String s = String.format("%,d", p.score);
                g.drawString(font, s, x + 110 - font.width(s), y, c);
                y += 13;
            }
        }
        double done = Math.max(0, Math.min(1, Session.time() / Session.song.length));
        g.fill(0, height - 2, width, height, 0x60000000);
        g.fill(0, height - 2, (int) (width * done), height, 0xFF000000 | Highway.PINK);
    }

    private static void health(GuiGraphics g, int x, int y, int w, double v) {
        g.fill(x - 1, y - 1, x + w + 1, y + 7, 0xFF0B0A14);
        boolean low = v < .25;
        g.fillGradient(x, y, x + (int) (w * v), y + 6, low ? 0xFFFF9A7A : 0xFFB6FF8A, low ? 0xFFC92A3A : 0xFF3FB03A);
        for (int i = 1; i < 10; i++) g.fill(x + w * i / 10, y, x + w * i / 10 + 1, y + 6, 0x700B0A14);
    }

    // ---------------------------------------------------------------- keys

    private int lane(int key) {
        int n = Session.me == null ? 4 : Session.me.part.lanes;
        int[] k = Config.now.keysFor(n);
        for (int i = 0; i < k.length && i < n; i++) if (k[i] == key) return i;
        if (n == 2) {
            int[] four = Config.now.keysFor(4);
            for (int i = 0; i < 4; i++) if (four[i] == key) return i / 2;
            return switch (key) { case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_Z -> 0; case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_X -> 1; default -> -1; };
        }
        if (n == 4) return switch (key) { case GLFW.GLFW_KEY_LEFT -> 0; case GLFW.GLFW_KEY_DOWN -> 1; case GLFW.GLFW_KEY_UP -> 2; case GLFW.GLFW_KEY_RIGHT -> 3; default -> -1; };
        if (n == 5) return switch (key) { case GLFW.GLFW_KEY_LEFT -> 0; case GLFW.GLFW_KEY_DOWN -> 1; case GLFW.GLFW_KEY_UP -> 3; case GLFW.GLFW_KEY_RIGHT -> 4; default -> -1; };
        return -1;
    }
    private static boolean ride() { return Session.scene == null && Session.song != null && Session.me != null && Styles.now() == Styles.Style.RAILS; }
    @Override public boolean mouseClicked(double mx, double my, int b) { if (ride() && !paused && !Session.failed) { if (b == 0) Aim.click(true); else if (b == 1) Session.boost(); return true; } return super.mouseClicked(mx, my, b); }
    @Override public boolean mouseReleased(double mx, double my, int b) { if (b == 0) Aim.click(false); return super.mouseReleased(mx, my, b); }
    private final java.util.Set<Integer> on = new java.util.HashSet<>();
    private void down(int l) { if (l >= 0 && l < 9 && !held[l]) { held[l] = true; if (!paused) Session.press(l); } }
    private void up(int l) { if (l >= 0 && l < 9 && held[l]) { held[l] = false; Session.release(l); } }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { escape(); return true; }
        if (Session.solo && (paused || Session.failed)) {
            if (key == GLFW.GLFW_KEY_R) { paused = false; Session.restart(); return true; }
            if (key == GLFW.GLFW_KEY_Q) { quit(); return true; }
            if (key == GLFW.GLFW_KEY_B && paused) { Session.auto(!Session.auto); return true; }
        }
        if (key == GLFW.GLFW_KEY_ENTER && Pad.justNow()) return true; // a controller mod's idea of the A button
        if (!Pad.justNow()) Pad.keyboard();
        if (key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT || key == GLFW.GLFW_KEY_ENTER) { if (lane(key) < 0) { Session.boost(); return true; } }
        if (ride()) { if (lane(key) >= 0 || key == GLFW.GLFW_KEY_SPACE) Aim.key(key, true); return true; }
        if (Session.me != null && Session.me.part.lanes == 2) { int l = lane(key); if (l >= 0 && on.add(key)) { up(l); down(l); } return true; } // several keys for each side: every one counts
        down(lane(key));
        return true; // nothing else hears the keys during a song
    }
    @Override public boolean keyReleased(int key, int scan, int mods) { Aim.key(key, false); int q = lane(key); on.remove(key); if (ride()) return true; if (Session.me != null && Session.me.part.lanes == 2) for (int k : on) if (lane(k) == q) return true; up(q); return true; }

    private void escape() {
        if (Session.failed && Session.solo) { quit(); return; }
        if (Session.solo && Session.on) {
            paused = !paused;
            if (paused) { on.clear(); for (int i = 0; i < 9; i++) up(i); }
            if (paused) Session.sound.pause(); else Session.sound.play();
        } else if (System.currentTimeMillis() < leaveAt || !Session.on && Session.solo) quit();
        else leaveAt = System.currentTimeMillis() + 2500;
    }
    private void quit() { boolean test = Session.testing(), story = Week.story; Week.stop(); Session.leave(); minecraft.setScreen(test ? EditorScreen.back : story ? new WeekScreen(null) : Stagehand.back()); }
    @Override public void onClose() { if (Session.song != null && Pad.justNow()) return; minecraft.setScreen(null); }

    private void gamepad() {
        int n = Session.me.part.lanes;
        if (paused || Session.failed && Session.solo) {
            if (Pad.pressed(Pad.START) || Pad.pressed(Pad.A) && paused) { if (paused) escape(); else { Session.restart(); } }
            else if (Pad.pressed(Pad.Y)) { paused = false; Session.restart(); }
            else if (Pad.pressed(Pad.X) && paused && Session.solo) Session.auto(!Session.auto);
            else if (Pad.pressed(Pad.B)) { quit(); return; }
        } else {
            if (Pad.pressed(Pad.START)) escape();
            if (!ride() && Pad.boost()) Session.boost();
        }
        if (ride()) return; // Aim does the rest
        boolean[] now = Pad.lanes(n);
        if (Config.now.strum) { // a guitar: hold the notes, then strum
            boolean strum = Pad.strummed();
            for (int i = 0; i < n && i < 9; i++) { if (pad[i] && (!now[i] || strum)) { pad[i] = false; up(i); } if (strum && now[i]) { pad[i] = true; down(i); } }
            return;
        }
        for (int i = 0; i < 9; i++) if (now[i] != pad[i]) { pad[i] = now[i]; if (now[i]) down(i); else up(i); }
    }
}
