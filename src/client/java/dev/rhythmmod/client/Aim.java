package dev.rhythmmod.client;

import dev.rhythmmod.client.devices.Wii;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/** Pointing at things on rails: with the mouse, by turning a Wii Remote, or with a controller's stick. In half screens from the middle. */
final class Aim {
    enum With { MOUSE, MOTION, TILT, STICK }
    static With with = With.MOUSE;
    static double x, y;
    /** somebody is aiming right now */
    static boolean on;
    private static boolean caught, key, click;
    private static double mx, my, baseX, baseY;
    private static long last;
    private static final TreeSet<Integer> pads = new TreeSet<>();
    private static final TreeSet<Integer> keys = new TreeSet<>();

    /** The middle of the screen, a bit up: where the road disappears. */
    static void centre() { x = 0; y = dev.rhythmmod.song.Rails.GONE; var r = Wii.one(); if (r != null) { double[] t = r.tilt(); baseX = t[0]; baseY = t[1]; } }
    /** How far beside a target still counts, compared to how big it is. */
    static double help() { return new double[]{1.15, 1.6, 2.4}[Math.max(0, Math.min(2, Config.now.aimHelp))] * (with == With.STICK || with == With.TILT ? 1.25 : 1); }

    static void start() { if (on) return; on = true; last = 0; pads.clear(); pads.addAll(Pad.down); keys.clear(); click = false; centre(); Wii.turned(); }
    /** Gives the pointer back. */
    static void stop() {
        if (on) { on = false; Wii.aim(false); }
        keys.clear(); click = false;
        free();
    }
    private static void free() {
        if (!caught) return;
        caught = false;
        var w = Minecraft.getInstance().getWindow();
        GLFW.glfwSetInputMode(w.getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        GLFW.glfwSetCursorPos(w.getWindow(), w.getScreenWidth() / 2.0, w.getScreenHeight() / 2.0);
    }

    /** Every frame while there's something to aim at. live = false while it's paused: then the pointer is free. */
    static void frame(boolean live) {
        start();
        Wii.aim(true);
        Minecraft mc = Minecraft.getInstance();
        var w = mc.getWindow();
        long now = System.nanoTime();
        double dt = last == 0 ? 0 : Math.min(.1, (now - last) / 1e9), half = w.getScreenHeight() / 2.0, wide = Math.max(1, w.getScreenWidth() / 2.0 / half) - .03;
        last = now;
        if (!live) { free(); Wii.turned(); keys.clear(); click = false; Session.follow(false); return; }
        double px = mc.mouseHandler.xpos(), py = mc.mouseHandler.ypos();
        if (StageCamera.Vr.on()) { // the hand points at the screen already
            if (px != mx || py != my) { with = With.MOUSE; x = (px - w.getScreenWidth() / 2.0) / half; y = py / half - 1; }
        } else if (!caught) {
            caught = true;
            GLFW.glfwSetInputMode(w.getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        } else if (px != mx || py != my) {
            if (Math.abs(px - mx) + Math.abs(py - my) > 1.5) with = With.MOUSE;
            x += (px - mx) / half * Config.now.aimSpeed; y += (py - my) / half * Config.now.aimSpeed;
        }
        mx = px; my = py;
        double[] t = Wii.turned();
        if (t != null) { // about fifteen degrees from the middle to the top
            if (Math.abs(t[0]) + Math.abs(t[1]) > .12 || with == With.TILT) with = With.MOTION;
            x += t[0] / 15 * Config.now.aimSpeed; y -= t[1] / 15 * Config.now.aimSpeed;
        }
        double[] s = Pad.sticks();
        if (s[0] != 0 || s[1] != 0) { with = With.STICK; double v = 2.7 * Config.now.aimSpeed * dt, l = Math.hypot(s[0], s[1]); x += s[0] * l * v; y += s[1] * l * v; }
        fire();
        if (with == With.TILT) {
            var r = Wii.one();
            if (r != null) { double[] q = r.tilt(); double k = 1 - Math.exp(-dt * 14); x += ((q[0] - baseX) / 20 * Config.now.aimSpeed - x) * k; y += (dev.rhythmmod.song.Rails.GONE - (q[1] - baseY) / 20 * Config.now.aimSpeed - y) * k; }
        }
        if (with == With.STICK && Config.now.aimHelp > 0) Session.pull(dt * (Config.now.aimHelp == 2 ? 9 : 4.5));
        x = Math.max(-wide, Math.min(wide, x));
        y = Math.max(-.97, Math.min(.97, y));
        Session.follow(held());
    }
    private static boolean held() { return click || !keys.isEmpty() || !pads.isEmpty() || Wii.firing(); }

    /** What the buttons of controllers and remotes do. */
    private static void fire() {
        int shots = 0;
        TreeSet<Integer> now = new TreeSet<>();
        for (int c : Pad.down) if (shoots(c)) { now.add(c); if (!pads.contains(c)) shots++; }
        pads.clear();
        pads.addAll(now);
        int w = Wii.fire();
        if ((w & 1) != 0) { shots++; var r = Wii.one(); if (r != null && !r.gyro() && (r.noGyro() || with != With.MOTION)) { if (with != With.TILT) { double[] q = r.tilt(); baseX = q[0] - x * 20 / Config.now.aimSpeed; baseY = q[1] + (y - dev.rhythmmod.song.Rails.GONE) * 20 / Config.now.aimSpeed; } with = With.TILT; } }
        if ((w & 2) != 0 || Pad.pressed(10)) centre();
        if ((w & 4) != 0 || Pad.pressed(Pad.Y)) Session.boost();
        for (; shots > 0; shots--) Session.shoot();
    }
    private static boolean shoots(int c) { return c == Pad.A || c == Pad.X || c == Pad.LB || c == Pad.RB || c == Pad.LT || c == Pad.RT || c >= Pad.RAW && c < Pad.AXIS; }

    static void key(int k, boolean down) { if (down) { if (keys.add(k)) Session.shoot(); } else keys.remove(k); }
    static void click(boolean down) { if (down && !click) Session.shoot(); click = down; }

    /** How it works, for the first seconds of a song. */
    static String[] hint() {
        return switch (with) {
            case MOUSE -> new String[]{"Aim with the mouse", "Click to shoot, or press any of your keys. Right click for Overdrive"};
            case MOTION -> new String[]{"Point with the remote", "B or A shoots. The D-pad puts the aim back in the middle, - is Overdrive"};
            case TILT -> new String[]{"Tilt the remote to aim", "B or A shoots. The D-pad puts the aim back in the middle, - is Overdrive"};
            case STICK -> new String[]{"Aim with a stick", Pad.called(Pad.RT) + " or " + Pad.called(Pad.A) + " shoots, " + Pad.called(Pad.Y) + " is Overdrive"};
        };
    }
    private Aim() {}
}
