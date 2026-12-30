package dev.rhythmmod.client.devices;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.client.Config;
import dev.rhythmmod.client.Highway;
import dev.rhythmmod.client.Session;
import dev.rhythmmod.lights.Board;
import dev.rhythmmod.lights.Chroma;
import dev.rhythmmod.lights.OpenRgb;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** The song on an RGB keyboard: your keys in their colours, a ripple for every hit, and the Overdrive meter on the F keys. */
public final class KeyLights {
    private static volatile Thread worker;
    private static volatile Map<Integer, Integer> picture;
    private static volatile String status = "";
    private static volatile boolean linked;
    private static long made;
    /** where a hit rippled out from: row, column, colour, when */
    private static final java.util.ArrayDeque<double[]> RIPPLES = new java.util.ArrayDeque<>();
    private static long[] seen = new long[0];

    public static String status() { return status; }
    public static boolean linked() { return linked; }

    public static synchronized void set(boolean on) {
        if (!on) { worker = null; return; }
        if (worker != null) return;
        status = "Looking for your keyboard...";
        Thread t = new Thread(KeyLights::run, "Keyboard lights");
        t.setDaemon(true);
        worker = t;
        t.start();
    }
    private static void run() {
        Board b = null;
        Map<Integer, Integer> last = null;
        long tried = 0, sent = 0;
        try {
            while (worker == Thread.currentThread()) {
                Map<Integer, Integer> p = picture;
                long now = System.nanoTime();
                try {
                    if (b == null && (tried == 0 || now - tried > 5_000_000_000L)) { b = find(); tried = System.nanoTime(); linked = b != null; status = b != null ? "Linked: " + b.name() : MISSING; last = null; if (b != null) RhythmMod.LOG.info("Keyboard lights: {}", b.name()); }
                    // only while the mod is on screen: the rest of the time the keyboard is its owner's
                    if (b != null && p == null && last != null) { b.close(); b = null; last = null; tried = System.nanoTime() - 4_800_000_000L; continue; }
                    if (b != null && p != null && (!p.equals(last) || now - sent > 1_000_000_000L)) { b.show(p); last = p; sent = now; }
                } catch (IOException | RuntimeException e) { RhythmMod.LOG.info("Keyboard lights stopped: {}", e.toString()); if (b != null) b.close(); b = null; linked = false; status = "The keyboard is gone. Looking again..."; tried = System.nanoTime(); }
                Thread.sleep(20);
            }
        } catch (InterruptedException e) { /* that's it */ }
        if (b != null) b.close();
        linked = false;
        status = "";
    }
    private static final String MISSING = "No keyboard found. Razer: Synapse has to run. Logitech: G HUB. Any other brand: OpenRGB, with its SDK server started";
    private static Board find() {
        try { return new OpenRgb(Integer.getInteger("rhythmmod.openrgb", 6742)); } catch (IOException e) { /* not running */ }
        if (Wii.WINDOWS || System.getProperty("rhythmmod.chroma") != null) try { return new Chroma(Integer.getInteger("rhythmmod.chroma", 54235)); } catch (IOException e) { /* no Razer things here */ }
        if (Wii.WINDOWS) try { return new Logitech(); } catch (Throwable e) { /* no Logitech either */ }
        return null;
    }

    // ---------------------------------------------------------------- Logitech

    public interface Registry extends StdCallLibrary { int RegGetValueW(Pointer key, WString sub, WString value, int flags, Pointer type, Pointer data, IntByReference size); }
    /** Logitech G keyboards. G HUB (and the older Gaming Software) say in the registry where the library for games is. */
    private static final class Logitech implements Board {
        private static WinWii.Logi lib;
        private final Map<Integer, Integer> now = new HashMap<>();
        Logitech() throws IOException {
            if (lib == null) {
                com.sun.jna.Memory m = new com.sun.jna.Memory(2048);
                m.clear();
                int e = Native.load("advapi32", Registry.class).RegGetValueW(Pointer.createConstant(0xFFFFFFFF80000002L), new WString("SOFTWARE\\Classes\\CLSID\\{a6519e67-7632-4375-afdf-caa889744403}\\ServerBinary"), null, 2, null, m, new IntByReference(2040));
                String f = e == 0 ? m.getWideString(0) : "";
                if (f.isBlank() || !new java.io.File(f).isFile()) throw new IOException("no Logitech software");
                lib = Native.load(f, WinWii.Logi.class);
            }
            if (lib.LogiLedInit() == 0) throw new IOException("Logitech's program isn't running");
            Thread.yield();
            lib.LogiLedSetTargetDevice(7);
            lib.LogiLedSaveCurrentLighting();
        }
        @Override public String name() { return "Logitech keyboard"; }
        @Override public void show(Map<Integer, Integer> keys) throws IOException {
            if (now.isEmpty()) lib.LogiLedSetLighting(6, 2, 12);
            for (Map.Entry<Integer, Integer> e : keys.entrySet()) {
                int c = e.getValue(), code = CODES.getOrDefault(e.getKey(), 0);
                if (code <= 0 || c == now.getOrDefault(e.getKey(), -1)) continue;
                now.put(e.getKey(), c);
                if (lib.LogiLedSetLightingForKeyWithScanCode(code, (c >> 16 & 255) * 100 / 255, (c >> 8 & 255) * 100 / 255, (c & 255) * 100 / 255) == 0) throw new IOException("Logitech said no");
            }
        }
        @Override public void close() { lib.LogiLedRestoreLighting(); lib.LogiLedShutdown(); }
    }
    private static final Map<Integer, Integer> CODES = new java.util.concurrent.ConcurrentHashMap<>();

    // ---------------------------------------------------------------- the picture

    private static int mix(int a, int b, double f) { f = Math.max(0, Math.min(1, f)); int o = 0; for (int s = 16; s >= 0; s -= 8) o |= (int) ((a >> s & 255) * (1 - f) + (b >> s & 255) * f) << s; return o; }
    private static boolean ours(Minecraft mc) { return Session.on || Session.loading || mc.screen != null && mc.screen.getClass().getName().startsWith("dev.rhythmmod."); }

    /** Every frame, thirty times a second at most. */
    public static void frame() {
        if (worker == null) return;
        long now = System.nanoTime();
        if (now - made < 33_000_000) return;
        made = now;
        if (CODES.isEmpty()) for (int k : Board.PLACES.keySet()) CODES.put(k, Math.max(0, GLFW.glfwGetKeyScancode(k)));
        Minecraft mc = Minecraft.getInstance();
        if (!ours(mc)) { picture = null; RIPPLES.clear(); return; }
        Session.Player me = Session.on ? Session.me : null;
        Map<Integer, Integer> m = new HashMap<>();
        double s = now / 1e9, beat = me == null ? s * 2 : Session.beat(), pulse = Config.now.effects < 2 ? .3 : Math.exp(-(beat - Math.floor(beat)) * 3.5);
        boolean hot = me != null && me.run.boosting(Session.time()), sad = me != null && me.missedAt != 0 && now - me.missedAt < 260_000_000L;
        for (Map.Entry<Integer, int[]> e : Board.PLACES.entrySet()) {
            int[] at = e.getValue();
            double wave = .5 + .5 * Math.sin(at[1] * .45 + at[0] * .7 - s * (hot ? 6 : 1.6));
            int c = hot ? mix(0x5A1E00, 0xE08A10, wave) : mix(0x120628, me == null ? 0x4A1E8A : 0x2A1050, wave);
            c = mix(c, hot ? 0xFFC040 : 0x5A2AA0, pulse * (hot ? .5 : .35));
            if (sad) c = mix(c, 0x900010, .5);
            m.put(e.getKey(), c);
        }
        if (me == null) menu(m); else song(m, me, now);
        for (var i = RIPPLES.iterator(); i.hasNext(); ) {
            double[] r = i.next();
            double age = (now - r[3]) / 1e9;
            if (age > .45) { i.remove(); continue; }
            for (Map.Entry<Integer, int[]> e : Board.PLACES.entrySet()) { int[] at = e.getValue(); double d = Math.abs(Math.hypot((at[0] - r[0]) * 1.2, at[1] - r[1]) - age * 16); if (d < 1.1) m.merge(e.getKey(), (int) r[2], (a, b) -> mix(a, b, (1.1 - d) * (1 - age / .45))); }
        }
        if (me != null) lanes(m, me, now); // your own keys always win
        picture = m;
    }
    private static void menu(Map<Integer, Integer> m) {
        for (int k : new int[]{263, 264, 265, 262}) m.put(k, Highway.CYAN);
        m.put(257, Highway.LIME); m.put(256, Highway.RED); m.put(32, Highway.PINK);
    }
    private static void song(Map<Integer, Integer> m, Session.Player me, long now) {
        // the number row: how it's going. The F keys: Overdrive
        for (int i = 0; i < 10; i++) m.put(i == 9 ? 48 : 49 + i, me.health * 10 > i + .3 ? mix(Highway.RED, Highway.LIME, me.health * 1.3 - .15) : 0x100408);
        double full = me.run.boosting(Session.time()) ? me.run.boostLeft(Session.time()) : me.run.energy;
        for (int i = 0; i < 12; i++) m.put(290 + i, full * 12 > i + .3 ? full >= .5 || me.run.boosting(Session.time()) ? 0xFFB52A : 0x8A5BFF : 0x0A0414);
        if (me.run.energy >= .5) { m.put(340, 0xFFB52A); m.put(344, 0xFFB52A); }
        m.put(256, 0x801018);
        int n = me.part.lanes;
        if (seen.length != n) seen = me.lit.clone();
        for (int l = 0; l < n; l++) if (me.lit[l] != seen[l]) { seen[l] = me.lit[l]; int[] at = Board.PLACES.get(Config.now.keysFor(n)[l]); if (at != null && RIPPLES.size() < 12) RIPPLES.add(new double[]{at[0], at[1], Highway.color(l, n), now}); }
    }
    private static void lanes(Map<Integer, Integer> m, Session.Player me, long now) {
        int n = me.part.lanes;
        double t = Session.time();
        double[] near = new double[n];
        for (int i = me.run.first(); i < me.part.notes.size(); i++) { var q = me.part.notes.get(i); if (q.time() > t + 420) break; if (q.lane() < n && me.run.waiting(i) && !q.kind().avoid()) near[q.lane()] = Math.max(near[q.lane()], 1 - Math.max(0, q.time() - t) / 420); }
        for (int l = 0; l < n; l++) {
            int k = Config.now.keysFor(n)[l], c = Highway.color(l, n);
            double lit = me.lit[l] == 0 ? 0 : 1 - (now - me.lit[l]) / 170e6;
            int v = me.run.held(l) || lit > 0 ? mix(c, 0xFFFFFF, me.run.held(l) ? .45 : lit * .8) : mix(0, c, .22 + .78 * near[l] * near[l]); // it brightens as a note comes
            if (Board.PLACES.containsKey(k)) m.put(k, v);
            if (n == 4) m.put(new int[]{263, 264, 265, 262}[l], v);
            if (n == 2) m.put(l == 0 ? 263 : 262, v);
        }
    }
    private KeyLights() {}
}
