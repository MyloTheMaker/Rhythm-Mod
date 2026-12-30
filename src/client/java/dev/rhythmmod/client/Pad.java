package dev.rhythmmod.client;

import com.mojang.blaze3d.platform.Window;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.IntConsumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;

/**
 * Controllers, without another mod: any of them, in any slot. Gamepads the computer knows by name use their real buttons. Everything else
 * (arcade sticks, dance mats, guitars, drums) works by button number and can be set up by pressing what you want in Settings > Keys.
 */
final class Pad {
    // 0-14 are GLFW's own gamepad buttons
    static final int A = 0, B = 1, X = 2, Y = 3, LB = 4, RB = 5, BACK = 6, START = 7, UP = 11, RIGHT = 12, DOWN = 13, LEFT = 14, LT = 15, RT = 16, SL = 17, SR = 18, SU = 19, SD = 20, TL = 21, TR = 22, TU = 23, TD = 24;
    private static final String[] NAMES = {"A", "B", "X", "Y", "LB", "RB", "Back", "Start", "Home", "L3", "R3", "D-pad up", "D-pad right", "D-pad down", "D-pad left", "LT", "RT", "Stick left", "Stick right", "Stick up", "Stick down", "R-stick left", "R-stick right", "R-stick up", "R-stick down"};
    private static final String[] SHORT = {"A", "B", "X", "Y", "LB", "RB", "Back", "Start", "Home", "L3", "R3", "Up", "Right", "Down", "Left", "LT", "RT", "SL", "SR", "SU", "SD", "RL", "RR", "RU", "RD"};
    /** buttons of controllers nobody knows the layout of: 100 + number, and their other axes */
    static final int RAW = 100, AXIS = 200, WII = dev.rhythmmod.wii.Remote.BASE;

    /** screens with things to pick that aren't buttons */
    interface Spots { List<int[]> spots(); }

    static TreeSet<Integer> down = new TreeSet<>();
    private static TreeSet<Integer> before = new TreeSet<>(), menu = new TreeSet<>(), menuBefore = new TreeSet<>();
    /** what the Keys screen does with the next button */
    static IntConsumer catcher;
    private static String name = "";
    private static long used;
    private static final Map<String, float[]> REST = new HashMap<>();
    /** for the check: buttons somebody pretends to press */
    static final TreeSet<Integer> pretend = new TreeSet<>();
    /** other mods that already move around menus with a controller */
    private static final boolean OTHER = List.of("controlify", "controllable", "midnightcontrols").stream().anyMatch(FabricLoader.getInstance()::isModLoaded);

    /** what a gamepad's button is called on the thing that's being used */
    static String button(int c) { if (wii) { int w = dev.rhythmmod.wii.Remote.which(dev.rhythmmod.client.devices.Wii.way(), c); if (w >= 0) return dev.rhythmmod.wii.Remote.name(w); } return called(c); }
    /** was a Wii Remote touched last? */
    static boolean wii;
    static String called(int c) { return c >= WII ? dev.rhythmmod.wii.Remote.name(c) : c >= AXIS ? "Axis " + ((c - AXIS) / 2 + 1) + ((c & 1) == 0 ? "-" : "+") : c >= RAW ? "Button " + (c - RAW + 1) : c >= 0 && c < NAMES.length ? NAMES[c] : "-"; }
    static String brief(int c) { return c >= WII ? dev.rhythmmod.wii.Remote.brief(c) : c >= AXIS ? "Ax" + ((c - AXIS) / 2 + 1) + ((c & 1) == 0 ? "-" : "+") : c >= RAW ? String.valueOf(c - RAW + 1) : c >= 0 && c < SHORT.length ? SHORT[c] : "-"; }
    static String controller() { return name; }
    static boolean there() { return !name.isEmpty(); }
    /** was the controller touched last, rather than the keyboard? */
    static boolean active() { return used != 0; }
    static void keyboard() { used = 0; }
    static boolean justNow() { return used != 0 && System.currentTimeMillis() - used < 160 || !menu.isEmpty(); }
    static String boostName() { return wii && active() ? button(dev.rhythmmod.wii.Remote.BOOST) : active() ? called(Config.now.padBoost.length > 0 ? Config.now.padBoost[0] : RT) : "Shift"; }

    // ---------------------------------------------------------------- lanes

    /** What the lanes are when nobody changed them: arrows on the left, the four buttons on the right, shoulders for the middle. */
    static int[][] normal(int lanes) {
        int[][] m = switch (lanes) {
            case 2 -> new int[][]{{LEFT, X, LB, SL, A}, {RIGHT, B, RB, SR, Y}};
            case 4 -> new int[][]{{LEFT, X, SL}, {DOWN, A, SD}, {UP, Y, SU}, {RIGHT, B, SR}};
            case 5 -> new int[][]{{LEFT, X, SL}, {DOWN, A, SD}, {LB, RB}, {UP, Y, SU}, {RIGHT, B, SR}};
            case 6 -> new int[][]{{LEFT}, {DOWN, UP}, {RIGHT}, {X}, {A, Y}, {B}};
            case 7 -> new int[][]{{LEFT}, {DOWN, UP}, {RIGHT}, {LB, RB}, {X}, {A, Y}, {B}};
            case 8 -> new int[][]{{LEFT}, {DOWN}, {UP}, {RIGHT}, {X}, {A}, {Y}, {B}};
            case 9 -> new int[][]{{LEFT}, {DOWN}, {UP}, {RIGHT}, {LB, RB}, {X}, {A}, {Y}, {B}};
            default -> new int[Math.max(1, lanes)][0];
        };
        for (int i = 0; i < m.length; i++) { m[i] = Arrays.copyOf(m[i], m[i].length + 1); m[i][m[i].length - 1] = RAW + i; }
        return m;
    }
    static int[][] of(int lanes) {
        if (lanes == 2) return Config.now.padTwo != null && Config.now.padTwo.length == 2 ? Config.now.padTwo : normal(2);
        int[][][] own = Config.now.pads;
        int k = Math.max(4, Math.min(9, lanes)) - 4;
        return own != null && own.length > k && own[k] != null && own[k].length == lanes ? own[k] : normal(lanes);
    }
    static void set(int lanes, int lane, int code) {
        if (Config.now.pads == null || Config.now.pads.length != 6) Config.now.pads = new int[6][][];
        int[][] m = of(lanes);
        int[][] c = new int[lanes][];
        // one button can't be two lanes
        for (int i = 0; i < lanes; i++) c[i] = i == lane ? new int[]{code} : Arrays.stream(m[i]).filter(x -> x != code).toArray();
        if (lanes == 2) Config.now.padTwo = c; else Config.now.pads[lanes - 4] = c;
    }
    static void reset(int lanes) { if (lanes == 2) Config.now.padTwo = null; else if (Config.now.pads != null && Config.now.pads.length == 6) Config.now.pads[lanes - 4] = null; }

    private static boolean any(TreeSet<Integer> s, int[] l) { for (int c : l) if (s.contains(c)) return true; return false; }
    /** Which lanes are down. Guitars only play when the strum bar moves. */
    static boolean[] lanes(int n) { boolean[] b = new boolean[9]; int[][] m = of(n); for (int i = 0; i < n && i < 9; i++) b[i] = any(down, m[i]); dev.rhythmmod.client.devices.Wii.lanes(b, n); return b; }
    static boolean pressed(int c) { return menu.contains(c) && !menuBefore.contains(c); }
    static boolean boost() { if (dev.rhythmmod.client.devices.Wii.boost(Session.me == null ? 4 : Session.me.part.lanes)) return true; for (int c : Config.now.padBoost) if (down.contains(c) && !before.contains(c)) return true; return false; }
    /** Where the sticks point, both of them, right and down: 0 when nobody touches them. */
    static double[] sticks() {
        double[] o = {0, 0};
        for (int j = GLFW.GLFW_JOYSTICK_1; j <= GLFW.GLFW_JOYSTICK_LAST; j++) if (GLFW.glfwJoystickPresent(j) && GLFW.glfwJoystickIsGamepad(j)) try (GLFWGamepadState g = GLFWGamepadState.calloc()) {
            if (GLFW.glfwGetGamepadState(j, g)) for (int s = 0; s < 4; s += 2) { double x = g.axes(s), y = g.axes(s + 1), l = Math.hypot(x, y); if (l > .16 && l > Math.hypot(o[0], o[1])) { double k = Math.min(1, (l - .16) / .8) / l; o[0] = x * k; o[1] = y * k; } }
        }
        return o;
    }
    static boolean strummed() { return pressed(UP) || pressed(DOWN); }

    // ---------------------------------------------------------------- reading them

    /** Every frame. */
    static void frame() {
        before = down;
        TreeSet<Integer> now = new TreeSet<>(pretend);
        String found = pretend.isEmpty() ? "" : "Pretend controller";
        for (int j = GLFW.GLFW_JOYSTICK_1; j <= GLFW.GLFW_JOYSTICK_LAST; j++) {
            if (!GLFW.glfwJoystickPresent(j)) continue;
            boolean known = GLFW.glfwJoystickIsGamepad(j);
            String n = known ? GLFW.glfwGetGamepadName(j) : GLFW.glfwGetJoystickName(j);
            if (n == null) n = "Controller";
            if (n.contains("RVL-CNT") || n.startsWith("Nintendo Wii Remote")) { if (dev.rhythmmod.client.devices.Wii.WINDOWS || dev.rhythmmod.client.devices.Wii.there()) continue; } // we read those ourselves, and better
            // some keyboards, mice and headsets call themselves joysticks
            if (!known && n.toLowerCase().matches(".*(keyboard|mouse|headset|touchpad|consumer|system control|virtual device).*")) continue;
            int had = now.size();
            if (known) pad(j, now); else raw(j, n, now);
            if (found.isEmpty() || now.size() > had) found = n;
        }
        List<Integer> fresh2 = new ArrayList<>();
        menuBefore = menu;
        menu = new TreeSet<>(now);
        boolean wiiNow = dev.rhythmmod.client.devices.Wii.frame(menu, fresh2);
        if (wiiNow) { wii = true; used = System.currentTimeMillis(); } else if (!now.isEmpty()) wii = false;
        if (wii && !dev.rhythmmod.client.devices.Wii.there()) wii = false;
        name = found.isEmpty() || wii ? dev.rhythmmod.client.devices.Wii.there() ? dev.rhythmmod.client.devices.Wii.title() : found : found;
        down = now;
        if (catcher != null && !fresh2.isEmpty()) { IntConsumer k = catcher; k.accept(fresh2.get(0)); return; }
        boolean fresh = false;
        for (int c : now) if (!before.contains(c)) fresh = true;
        if (!now.isEmpty()) used = System.currentTimeMillis();
        if (!fresh && now.isEmpty() && before.isEmpty()) return;
        if (catcher != null) { for (int c : now) if (!before.contains(c)) { IntConsumer k = catcher; k.accept(c); break; } }
    }
    private static void side(TreeSet<Integer> s, float v, int code) { if (v > (before.contains(code) ? .35f : .52f)) s.add(code); }
    private static void pad(int j, TreeSet<Integer> s) {
        try (GLFWGamepadState g = GLFWGamepadState.calloc()) {
            if (!GLFW.glfwGetGamepadState(j, g)) return;
            for (int i = 0; i <= 14; i++) if (g.buttons(i) != 0) s.add(i);
            side(s, g.axes(4), LT); side(s, g.axes(5), RT);
            float x = g.axes(0), y = g.axes(1), u = g.axes(2), v = g.axes(3);
            side(s, -x, SL); side(s, x, SR); side(s, -y, SU); side(s, y, SD); side(s, -u, TL); side(s, u, TR); side(s, -v, TU); side(s, v, TD);
        }
    }
    private static void raw(int j, String n, TreeSet<Integer> s) {
        ByteBuffer b = GLFW.glfwGetJoystickButtons(j), h = GLFW.glfwGetJoystickHats(j);
        FloatBuffer a = GLFW.glfwGetJoystickAxes(j);
        // hats are listed again among the buttons: leave those out
        int hats = h == null ? 0 : h.remaining();
        if (b != null) for (int i = 0; i < b.remaining() - hats * 4 && i < 90; i++) if (b.get(i) != 0) s.add(RAW + i);
        for (int i = 0; i < hats; i++) { int v = h.get(i); if ((v & 1) != 0) s.add(UP); if ((v & 2) != 0) s.add(RIGHT); if ((v & 4) != 0) s.add(DOWN); if ((v & 8) != 0) s.add(LEFT); }
        if (a == null) return;
        // some axes rest at one end
        float[] rest = REST.get(j + n);
        if (rest == null || rest.length != a.remaining()) { rest = new float[a.remaining()]; for (int i = 0; i < rest.length; i++) rest[i] = Math.abs(a.get(i)) > .8f ? Math.signum(a.get(i)) : 0; REST.put(j + n, rest); }
        for (int i = 0; i < rest.length && i < 30; i++) {
            float v = a.get(i) - rest[i];
            side(s, -v, AXIS + i * 2); side(s, v, AXIS + i * 2 + 1);
            if (i < 2 && rest[i] == 0) { side(s, -v, i == 0 ? SL : SU); side(s, v, i == 0 ? SR : SD); }
        }
    }

    // ---------------------------------------------------------------- menus

    private static double cx = -1, cy;
    private static long again;
    private static int going;

    private static boolean ours(Screen s) { return s != null && s.getClass().getName().startsWith("dev.rhythmmod.") && !(s instanceof PlayScreen); }

    /** Moves around the mod's own menus. The game's menus are left to the game and to controller mods. */
    static void menu(Minecraft mc) {
        Screen s = mc.screen;
        if (!ours(s) || OTHER || catcher != null || wii && s instanceof WiiScreen) return; // there you press everything, just to see it
        // the left stick moves the pointer, everything else jumps
        double sx = 0, sy = 0;
        for (int j = GLFW.GLFW_JOYSTICK_1; j <= GLFW.GLFW_JOYSTICK_LAST; j++) if (GLFW.glfwJoystickPresent(j) && GLFW.glfwJoystickIsGamepad(j)) try (GLFWGamepadState g = GLFWGamepadState.calloc()) { if (GLFW.glfwGetGamepadState(j, g)) { sx = Math.abs(g.axes(0)) > .2 ? g.axes(0) : sx; sy = Math.abs(g.axes(1)) > .2 ? g.axes(1) : sy; } }
        if (menu.isEmpty() && menuBefore.isEmpty() && sx == 0 && sy == 0) return;
        if (cx < 0 || cx > s.width || cy > s.height) { cx = s.width * .7; cy = s.height * .5; }
        if (sx != 0 || sy != 0) { used = System.currentTimeMillis(); point(mc, s, cx + sx * Math.abs(sx) * 5, cy + sy * Math.abs(sy) * 5); }
        int go = menu.contains(UP) ? UP : menu.contains(DOWN) ? DOWN : menu.contains(LEFT) ? LEFT : menu.contains(RIGHT) ? RIGHT : -1;
        long now = System.currentTimeMillis();
        if (go >= 0 && (go != going || now > again)) { again = now + (go != going ? 330 : 95); going = go; jump(mc, s, go); }
        if (go < 0) going = -1;
        if (pressed(A) || pressed(RAW)) click(s, 0);
        else if (pressed(X)) click(s, 1);
        else if (pressed(B) || pressed(BACK) || pressed(RAW + 1)) s.onClose();
        else if (pressed(LB)) s.mouseScrolled(cx, cy, 0, 2);
        else if (pressed(RB)) s.mouseScrolled(cx, cy, 0, -2);
        else if (pressed(Y) || pressed(START)) { if (s instanceof SongScreen q) q.start(); else if (s instanceof WeekScreen q) q.play(); }
    }
    private static void click(Screen s, int button) { s.mouseClicked(cx, cy, button); s.mouseReleased(cx, cy, button); }
    private static void point(Minecraft mc, Screen s, double x, double y) {
        cx = Math.max(1, Math.min(s.width - 1, x)); cy = Math.max(1, Math.min(s.height - 1, y));
        Window w = mc.getWindow();
        GLFW.glfwSetCursorPos(w.getWindow(), cx * w.getScreenWidth() / w.getGuiScaledWidth(), cy * w.getScreenHeight() / w.getGuiScaledHeight());
    }
    private static void jump(Minecraft mc, Screen s, int go) {
        int dx = go == LEFT ? -1 : go == RIGHT ? 1 : 0, dy = go == UP ? -1 : go == DOWN ? 1 : 0;
        List<int[]> all = new ArrayList<>();
        for (GuiEventListener c : s.children()) if (c instanceof AbstractWidget w && w.visible && w.active) {
            // left and right change a setting you're on
            if (dx != 0 && w instanceof Ui.Pick p && w.isMouseOver(cx, cy)) { p.step.accept(dx); return; }
            all.add(new int[]{w.getX(), w.getY(), w.getWidth(), w.getHeight()});
        }
        if (s instanceof Spots p) all.addAll(p.spots());
        int[] best = null;
        double least = 1e9;
        for (int[] r : all) {
            if (cx >= r[0] && cx < r[0] + r[2] && cy >= r[1] && cy < r[1] + r[3]) continue;
            double nx = Math.max(r[0], Math.min(r[0] + r[2], cx)) - cx, ny = Math.max(r[1], Math.min(r[1] + r[3], cy)) - cy, mx = r[0] + r[2] / 2.0 - cx, my = r[1] + r[3] / 2.0 - cy;
            double ahead = dx != 0 ? mx * dx : my * dy, along = dx != 0 ? nx * dx : ny * dy, off = Math.abs(dx != 0 ? ny : nx);
            if (ahead <= 1 || along < 0) continue;
            double far = Math.max(0, along) + off * 3 + ahead * .05;
            if (far < least) { least = far; best = r; }
        }
        boolean list = s instanceof Spots p && p.spots().stream().anyMatch(r -> cx >= r[0] && cx < r[0] + r[2] && cy >= r[1] && cy < r[1] + r[3]);
        if (list && dy != 0 && (best == null || least > 14)) { s.mouseScrolled(cx, cy, 0, -dy * .5); return; } // the list goes on
        if (best != null) point(mc, s, best[0] + best[2] / 2.0, best[1] + best[3] / 2.0);
    }
    /** Shows where the controller points, and what its buttons do. */
    static void draw(GuiGraphics g, Screen s) {
        if (!active() || OTHER || !there() || !ours(s) || cx < 0) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 450);
        var p = Styles.pen(g);
        p.circle(cx, cy, 5.5, 3, 0xFF14121F); p.circle(cx, cy, 5.5, 1.5, 0xFF000000 | Highway.PINK);
        g.pose().popPose();
    }
    private Pad() {}
}
