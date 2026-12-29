package dev.rhythmmod.client;

import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;

/** What you see while playing: the notes, the scores and the world behind them. */
public class PlayScreen extends Screen {
    private CameraType view;
    private boolean hidden, entered, paused;
    private long leaveAt;
    private final boolean[] held = new boolean[9], pad = new boolean[9];
    private boolean padMenu;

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
        if (!entered) return;
        minecraft.options.setCameraType(view);
        minecraft.options.hideGui = hidden;
        for (int i = 0; i < 9; i++) if (held[i]) { held[i] = false; Session.release(i); }
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float p) {}
    @Override protected void renderBlurredBackground(float p) {}

    /** Where each highway goes, and how big a lane can be there. */
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        if (Session.song == null) { onClose(); return; }
        gamepad();
        Session.Player me = Session.me;
        double t = Session.time();
        Session.Player foe = null;
        for (Session.Player p : Session.players.values()) if (p.side != me.side && (foe == null || p.part.id.equals("opponent") && !foe.part.id.equals("opponent"))) foe = p;
        boolean duel = foe != null;
        double room = duel ? width * .42 : width * .5, lane = Math.min(height / 8.2, Math.min(44, room / (me.part.lanes + .3)));
        double at = Config.now.center && !duel || !Config.now.camera && !duel ? width / 2.0 : duel ? width - me.part.lanes * lane / 2 - 14 : Math.min(width * .73, width - me.part.lanes * lane / 2 - 14);
        Styles.Style style = Styles.now();
        boolean arrows = style == Styles.Style.CLASSIC || style == Styles.Style.DANCE, mid = Config.now.center && !duel || !Config.now.camera && !duel, both = arrows || style.strip || style == Styles.Style.STAGE || style == Styles.Style.ROCK || style == Styles.Style.KEYS || style == Styles.Style.TILES;
        double speed = Session.chart.speed * Config.now.speed;
        if (duel) {
            if (both && !arrows) board(g, style, foe, Session.song, t, speed, Session.rate, style.strip ? 0 : 6, style.strip ? height * .2 : height * .1, style.strip ? width : width * .42, style.strip ? height * .42 : height * .84, false);
            else { double fl = Math.min(lane * .92, room / (foe.part.lanes + .3)); new Highway(foe, foe.part.lanes * fl / 2 + 14, fl, height).draw(g, t, false); }
        }
        if (arrows) new Highway(me, at, lane, height).draw(g, t, true);
        else {
            boolean open = style == Styles.Style.CIRCLES || style == Styles.Style.TARGETS;
            double l = style.strip ? 0 : duel ? width * .54 : mid ? width * (open ? .1 : .22) : width * (open ? .4 : .48), r = style.strip ? width : mid ? width - l : width - 8;
            at = (l + r) / 2;
            board(g, style, me, Session.song, t, speed, Session.rate, l, style.strip ? height * (duel ? .52 : .54) : 8, r, style.strip ? height * (duel ? .76 : .86) : height * (duel ? .84 : .97), true);
        }
        if (arrows && Session.me != null) energy(g, t, duel);
        bars(g, me, foe);
        if (Session.auto) Highway.text(g, "BOTPLAY", at, arrows ? height * .5 - 34 : 18, 1.5, (int) (150 + 100 * Math.sin(System.currentTimeMillis() / 350.0)) << 24 | 0xFFFFFF);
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
            Highway.text(g, Session.solo ? "R to try again, Esc to leave" : "Cheer for the others!", width / 2.0, height * .55, 1.2, 0xFFFFFFFF);
        } else if (paused) {
            g.fill(0, 0, width, height, 0xA0000008);
            Highway.text(g, "Paused", width / 2.0, height * .36, 3, 0xFFFFFFFF);
            Highway.text(g, "Esc to go on   R to restart   Q to leave", width / 2.0, height * .52, 1.2, 0xFFDDDDEE);
            if (!Tutorial.on()) Highway.text(g, "B: botplay is " + (Session.auto ? "on" : "off"), width / 2.0, height * .6, 1.2, Session.auto ? 0xFF000000 | Highway.LIME : 0xFFDDDDEE);
        } else if (System.currentTimeMillis() < leaveAt) Highway.text(g, "Press Esc again to leave the song", width / 2.0, height * .3, 1.2, 0xFFFFFFFF);
    }

    /** Somebody's notes in the style that was picked, in a box. */
    static void board(GuiGraphics g, Styles.Style s, Session.Player p, dev.rhythmmod.song.Song song, double t, double speed, double rate, double x0, double y0, double x1, double y1, boolean mine) {
        if (s == Styles.Style.CLASSIC || s == Styles.Style.DANCE) { double w = Math.min((y1 - y0) / 7, Math.min(40, (x1 - x0) / (p.part.lanes + .3))); new Highway(p, (x0 + x1) / 2, w, (int) y0, (int) y1, song, speed, rate, s == Styles.Style.DANCE).draw(g, t, mine); }
        else Styles.draw(g, s, p, song, t, speed, rate, x0, y0, x1, y1, mine);
    }
    /** Overdrive, for the styles without a ring for it. */
    private void energy(GuiGraphics g, double t, boolean duel) {
        if (Tutorial.on()) return;
        var r = Session.me.run;
        boolean on = r.boosting(t), ready = r.energy >= .5;
        int x = duel ? width - 114 : 12, y = duel ? height - (Config.now.down ? 14 : 40) : 54, c = 0xFF000000 | (on || ready ? Highway.GOLD : 0x8F7CFF);
        g.fill(x - 1, y - 1, x + 101, y + 4, 0xFF0B0A14);
        g.fill(x, y, x + (int) (100 * (on ? r.boostLeft(t) : r.energy)), y + 3, c);
        if (on || ready) g.drawString(font, on ? "OVERDRIVE x2" : "Shift: Overdrive!", x, y + 6, c, true);
    }

    private void bars(GuiGraphics g, Session.Player me, Session.Player foe) {
        if (foe != null) { // tug of war
            long a = 0, b = 0;
            int na = 0, nb = 0;
            for (Session.Player p : Session.players.values()) if (p.side == me.side) { a += p.score; na++; } else { b += p.score; nb++; }
            double x = a / (double) Math.max(1, na), y = b / (double) Math.max(1, nb), share = foe.bot ? me.health : x + y < 1 ? .5 : .5 + Math.max(-.5, Math.min(.5, (x - y) / Math.max(4000, (x + y) * .35)));
            int w = (int) (width * .4), l = (width - w) / 2, top = Config.now.down ? 14 : height - 22, cut = l + (int) (w * (1 - share));
            g.fill(l - 2, top - 2, l + w + 2, top + 8, 0xFF0B0A14);
            g.fill(l, top, cut, top + 6, 0xFF000000 | Highway.RED);
            g.fill(cut, top, l + w, top + 6, 0xFF000000 | Highway.LIME);
            g.fill(cut - 1, top - 3, cut + 1, top + 9, 0xFFFFFFFF);
            g.drawString(font, String.format("%,d", (int) y), l, top + 11, 0xFFFFC0C0);
            String s = String.format("%,d  %.1f%%  %d missed", me.score, me.acc * 100, me.run.counts[4]);
            g.drawString(font, s, l + w - font.width(s), top + 11, 0xFFE6FFE0);
        } else {
            int x = 12, y = 12;
            Highway.text(g, String.format("%,d", me.score), x + 40, y + 6, 1.7, 0xFFFFFFFF);
            g.drawString(font, String.format("%.1f%%   %s   %d missed", me.acc * 100, me.run.grade(), me.run.counts[4]), x, y + 20, 0xFFD8D8E8);
            g.fill(x - 1, y + 32, x + 101, y + 38, 0xFF0B0A14);
            g.fill(x, y + 33, x + (int) (100 * me.health), y + 37, 0xFF000000 | (me.health < .25 ? Highway.RED : Highway.LIME));
        }
        // the rest of the band
        int y = foe != null ? 30 : 74;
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

    // ---------------------------------------------------------------- keys

    private int lane(int key) {
        int n = Session.me == null ? 4 : Session.me.part.lanes;
        int[] k = Config.now.keysFor(n);
        for (int i = 0; i < k.length && i < n; i++) if (k[i] == key) return i;
        if (n == 4) return switch (key) { case GLFW.GLFW_KEY_LEFT -> 0; case GLFW.GLFW_KEY_DOWN -> 1; case GLFW.GLFW_KEY_UP -> 2; case GLFW.GLFW_KEY_RIGHT -> 3; default -> -1; };
        if (n == 5) return switch (key) { case GLFW.GLFW_KEY_LEFT -> 0; case GLFW.GLFW_KEY_DOWN -> 1; case GLFW.GLFW_KEY_UP -> 3; case GLFW.GLFW_KEY_RIGHT -> 4; default -> -1; };
        return -1;
    }
    private void down(int l) { if (l >= 0 && l < 9 && !held[l]) { held[l] = true; if (!paused) Session.press(l); } }
    private void up(int l) { if (l >= 0 && l < 9 && held[l]) { held[l] = false; Session.release(l); } }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { escape(); return true; }
        if (Session.solo && (paused || Session.failed)) {
            if (key == GLFW.GLFW_KEY_R) { paused = false; Session.restart(); return true; }
            if (key == GLFW.GLFW_KEY_Q) { quit(); return true; }
            if (key == GLFW.GLFW_KEY_B && paused) { Session.auto(!Session.auto); return true; }
        }
        if (key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT || key == GLFW.GLFW_KEY_ENTER) { if (lane(key) < 0) { Session.boost(); return true; } }
        down(lane(key));
        return true; // nothing else hears the keys during a song
    }
    @Override public boolean keyReleased(int key, int scan, int mods) { up(lane(key)); return true; }

    private void escape() {
        if (Session.failed && Session.solo) { quit(); return; }
        if (Session.solo && Session.on) {
            paused = !paused;
            if (paused) Session.sound.pause(); else Session.sound.play();
        } else if (System.currentTimeMillis() < leaveAt || !Session.on && Session.solo) quit();
        else leaveAt = System.currentTimeMillis() + 2500;
    }
    private void quit() { Week.stop(); Session.leave(); minecraft.setScreen(null); }
    @Override public void onClose() { minecraft.setScreen(null); }

    /** Controllers work without another mod: the arrows and the four buttons are the lanes, the shoulders are the outer ones. */
    private void gamepad() {
        if (!GLFW.glfwJoystickPresent(GLFW.GLFW_JOYSTICK_1) || !GLFW.glfwJoystickIsGamepad(GLFW.GLFW_JOYSTICK_1)) return;
        int n = Session.me.part.lanes;
        boolean[] now = new boolean[9];
        try (GLFWGamepadState s = GLFWGamepadState.malloc()) {
            if (!GLFW.glfwGetGamepadState(GLFW.GLFW_JOYSTICK_1, s)) return;
            int L = GLFW.GLFW_GAMEPAD_BUTTON_DPAD_LEFT, D = GLFW.GLFW_GAMEPAD_BUTTON_DPAD_DOWN, U = GLFW.GLFW_GAMEPAD_BUTTON_DPAD_UP, R = GLFW.GLFW_GAMEPAD_BUTTON_DPAD_RIGHT,
                X = GLFW.GLFW_GAMEPAD_BUTTON_X, A = GLFW.GLFW_GAMEPAD_BUTTON_A, Y = GLFW.GLFW_GAMEPAD_BUTTON_Y, B = GLFW.GLFW_GAMEPAD_BUTTON_B, LB = GLFW.GLFW_GAMEPAD_BUTTON_LEFT_BUMPER, RB = GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER;
            if (n == 4) for (int[] m : new int[][]{{L, 0}, {D, 1}, {U, 2}, {R, 3}, {X, 0}, {A, 1}, {Y, 2}, {B, 3}}) now[m[1]] |= s.buttons(m[0]) != 0;
            else if (n == 5) for (int[] m : new int[][]{{L, 0}, {D, 1}, {U, 3}, {R, 4}, {X, 0}, {A, 1}, {Y, 3}, {B, 4}, {LB, 2}, {RB, 2}}) now[m[1]] |= s.buttons(m[0]) != 0;
            else {
                int[][] map = {{L, R, A, Y, B}, {L, D, R, X, A, B}, {L, D, R, LB, X, A, B}, {L, D, U, R, X, A, Y, B}, {L, D, U, R, LB, X, A, Y, B}};
                for (int i = 0; i < n; i++) now[i] = s.buttons(map[n - 5][i]) != 0;
                if (n == 7 || n == 9) now[n / 2] |= s.buttons(RB) != 0;
            }
            if (s.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER) > .5f || s.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER) > .5f) Session.boost();
            boolean menu = s.buttons(GLFW.GLFW_GAMEPAD_BUTTON_START) != 0;
            if (menu && !padMenu) escape();
            padMenu = menu;
        }
        for (int i = 0; i < 9; i++) if (now[i] != pad[i]) { pad[i] = now[i]; if (now[i]) down(i); else up(i); }
    }
}
