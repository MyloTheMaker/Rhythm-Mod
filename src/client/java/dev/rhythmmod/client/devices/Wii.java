package dev.rhythmmod.client.devices;

import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.client.Config;
import dev.rhythmmod.wii.Remote;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** The Wii Remotes that are there: finds them, keeps reading them, and turns them into lanes and menu buttons. */
public final class Wii {
    private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    public static final boolean WINDOWS = OS.contains("win"), LINUX = OS.contains("linux");
    /** what this frame and the one before had down */
    private static final class Held { TreeSet<Integer> now = new TreeSet<>(), before = new TreeSet<>(); }
    private static final Map<Remote, Held> DOWN = new HashMap<>();
    public static final List<Remote> ALL = new CopyOnWriteArrayList<>();
    private static final Map<String, Long> LATER = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Remote> AT = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile Thread finder;
    private static volatile boolean broken;
    private static Remote last;
    private static long shakenAt;
    private static boolean shaken;

    // ---------------------------------------------------------------- finding them

    public static void start() {
        if (finder != null || !(WINDOWS || LINUX) || !Config.now.wii) return;
        Thread t = new Thread(() -> { while (finder == Thread.currentThread()) { look(); try { Thread.sleep(connecting ? 700 : 2500); } catch (InterruptedException e) { return; } } }, "Wii Remotes");
        t.setDaemon(true);
        finder = t;
        t.start();
    }
    public static void stop() { finder = null; ALL.forEach(Remote::close); }
    private static void look() {
        if (broken) return;
        try {
            for (String p : WINDOWS ? WinWii.paths() : files()) {
                Remote had = AT.get(p);
                if (had != null && had.open || LATER.getOrDefault(p, 0L) > System.nanoTime()) continue;
                Remote.Link link;
                try { link = WINDOWS ? WinWii.open(p) : new Raw(p); denied = false; } catch (IOException e) { if (LINUX) denied = true; wait(p); continue; }
                int slot = 0;
                while (taken(slot)) slot++;
                Remote r = new Remote(link, slot);
                AT.put(p, r);
                Thread t = new Thread(() -> run(r, p), "Wii Remote");
                t.setDaemon(true);
                t.start();
            }
        } catch (Throwable e) { broken = true; RhythmMod.LOG.warn("Can't look for Wii Remotes: {}", e.toString()); }
    }
    private static void wait(String p) { LATER.put(p, System.nanoTime() + (connecting ? 1_000_000_000L : 4_000_000_000L)); }
    private static boolean taken(int slot) { for (Remote r : AT.values()) if (r.open && r.slot == slot) return true; return false; }
    private static void run(Remote r, String p) {
        // Windows also lists remotes that are off: only the ones that answer count
        Thread t = new Thread(() -> { try { for (int i = 0; i < 100 && r.open && !r.alive; i++) Thread.sleep(30); } catch (InterruptedException e) { return; } if (r.open && r.alive) { ALL.add(r); r.buzz(180); RhythmMod.LOG.info("Wii Remote {} connected", r.slot + 1); } }, "Wii Remote hello");
        t.setDaemon(true);
        t.start();
        r.run();
        if (ALL.remove(r)) RhythmMod.LOG.info("Wii Remote {} is gone: {}", r.slot + 1, r.lost);
        AT.remove(p, r);
        wait(p);
    }

    /** Linux gives every such device a file. */
    private static List<String> files() throws IOException {
        List<String> l = new ArrayList<>();
        Path d = Path.of("/sys/class/hidraw");
        if (!Files.isDirectory(d)) return l;
        try (DirectoryStream<Path> s = Files.newDirectoryStream(d)) { for (Path p : s) try { if (Files.readString(p.resolve("device/uevent")).toUpperCase(Locale.ROOT).matches("(?s).*HID_ID=\\w+:0*57E:0*(306|330)\\b.*")) l.add("/dev/" + p.getFileName()); } catch (IOException e) { /* it just went away */ } }
        return l;
    }
    /** Linux: it's there, but only the administrator may read it */
    public static volatile boolean denied;
    private static final class Raw implements Remote.Link {
        private final RandomAccessFile f;
        private final LinkedBlockingQueue<byte[]> q = new LinkedBlockingQueue<>(400);
        private volatile IOException gone;
        Raw(String p) throws IOException {
            f = new RandomAccessFile(p, "rw");
            Thread t = new Thread(() -> { byte[] b = new byte[64]; try { while (true) { int n = f.read(b); if (n <= 0) throw new IOException("closed"); byte[] r = java.util.Arrays.copyOf(b, n); if (!q.offer(r)) { q.poll(); q.offer(r); } } } catch (IOException e) { gone = e; } }, "Wii Remote reader");
            t.setDaemon(true);
            t.start();
        }
        @Override public byte[] read(int ms) throws IOException { try { byte[] b = q.poll(ms, TimeUnit.MILLISECONDS); if (b == null && gone != null) throw gone; return b; } catch (InterruptedException e) { throw new IOException("stopped"); } }
        @Override public void write(byte[] b) throws IOException { f.write(b); }
        @Override public void close() { try { f.close(); } catch (IOException e) { /* fine */ } }
    }

    // ---------------------------------------------------------------- connecting

    public static volatile boolean connecting;
    public static volatile String said = "";
    public static void connect() {
        if (connecting) return;
        start();
        connecting = true;
        broken = false;
        said = "Looking... press the red SYNC button now";
        int had = ALL.size();
        Thread t = new Thread(() -> {
            try {
                if (WINDOWS) WinWii.log = RhythmMod.LOG::info;
                int n = WINDOWS ? WinWii.connect(40, () -> connecting && ALL.size() <= had, s -> said = s) : LINUX ? linux() : 0;
                LATER.clear();
                // the first time, Windows takes a while to set it up
                for (int i = 0; i < 200 && connecting && n > 0 && ALL.size() <= had; i++) Thread.sleep(100);
                if (ALL.size() > had) said = "Connected! Next time just press any button on it";
                else if (n > 0) said = "It's paired, but doesn't answer yet. Press a button on it, or press Forget and try again";
                else if (said.startsWith("Looking")) said = "Didn't find one. Are its four lights blinking? Press SYNC and try again";
            } catch (Throwable e) { said = "That didn't work: " + e.getMessage(); RhythmMod.LOG.warn("Connecting a Wii Remote: {}", e.toString()); }
            connecting = false;
        }, "Wii Remote connect");
        t.setDaemon(true);
        t.start();
    }
    public static void cancel() { connecting = false; said = ""; }
    public static void forget() {
        Thread t = new Thread(() -> { try { int n = WinWii.forget(); said = n == 0 ? "There was none to forget" : "Forgotten. Now press Connect, then SYNC on the remote"; } catch (Throwable e) { said = "That didn't work: " + e.getMessage(); } }, "Wii Remote forget");
        t.setDaemon(true);
        t.start();
    }
    /** Linux knows the trick by itself; its Bluetooth program only has to be told. */
    private static int linux() throws IOException, InterruptedException {
        for (int k = 0; k < 4 && connecting; k++) {
            ctl("--timeout", "8", "scan", "on");
            for (String l : ctl("devices").split("\n")) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("Device ((?:[0-9A-F]{2}:){5}[0-9A-F]{2}) Nintendo RVL-").matcher(l);
                if (!m.find()) continue;
                said = "Found one! Pairing...";
                ctl("--timeout", "15", "pair", m.group(1)); ctl("trust", m.group(1)); ctl("--timeout", "10", "connect", m.group(1));
                if (ctl("info", m.group(1)).contains("Connected: yes")) return 1;
            }
        }
        return 0;
    }
    private static String ctl(String... a) throws IOException, InterruptedException {
        List<String> c = new ArrayList<>(List.of("bluetoothctl"));
        c.addAll(List.of(a));
        Process p = new ProcessBuilder(c).redirectErrorStream(true).redirectInput(ProcessBuilder.Redirect.from(new java.io.File("/dev/null"))).start();
        StringBuffer s = new StringBuffer();
        Thread t = new Thread(() -> { try { s.append(new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)); } catch (IOException e) { /* that's all */ } });
        t.setDaemon(true);
        t.start();
        if (!p.waitFor(25, TimeUnit.SECONDS)) p.destroyForcibly();
        t.join(1000);
        return s.toString();
    }

    // ---------------------------------------------------------------- playing with them

    public static boolean there() { return !ALL.isEmpty(); }
    /** The one that was touched last. */
    public static Remote one() { if (last == null || !last.open) last = ALL.isEmpty() ? null : ALL.get(0); return last; }
    public static Remote.Way way() { Remote r = one(); return r == null ? "upright".equals(Config.now.wiiHold) ? Remote.Way.UPRIGHT : Remote.Way.SIDEWAYS : r.way(Config.now.wiiHold); }
    /** nothing plugged in, so only two buttons are in easy reach */
    public static boolean bare() { Remote r = one(); return r != null && (r.way(Config.now.wiiHold) == Remote.Way.SIDEWAYS || r.way(Config.now.wiiHold) == Remote.Way.UPRIGHT); }
    public static String title() { Remote r = one(); if (r == null) return ""; Remote.Way w = way(); return r.ext == Remote.Ext.PRO ? "Wii U Pro Controller" : w == Remote.Way.SIDEWAYS || w == Remote.Way.UPRIGHT ? "Wii Remote" : "Wii Remote + " + (w == Remote.Way.NUNCHUK ? "Nunchuk" : w.title); }

    /** Once a frame: everything that's down. Gives back the menu buttons it means, and whether something new was pressed. */
    public static boolean frame(TreeSet<Integer> menu, List<Integer> fresh) {
        if (DOWN.isEmpty() && ALL.isEmpty()) return false;
        DOWN.keySet().retainAll(ALL);
        boolean any = false;
        for (Remote r : ALL) {
            Held h = DOWN.computeIfAbsent(r, x -> new Held());
            h.before = h.now;
            h.now = new TreeSet<>(r.take());
            Remote.Way w = r.way(Config.now.wiiHold);
            for (int c : h.now) {
                if (c < Remote.SWING) { any = true; int m = Remote.means(w, c); if (m >= 0) menu.add(m); }
                if (!h.before.contains(c)) { fresh.add(c); if (c < Remote.SWING) last = r; }
            }
        }
        return any;
    }
    private static String key(Remote.Way w, int n) { return w.name().toLowerCase(Locale.ROOT) + n; }
    public static int[][] of(Remote.Way w, int n) { int[][] m = Config.now.wiiLanes.get(key(w, n)); return m != null && m.length == n ? m : Remote.lanes(w, n); }
    public static void set(Remote.Way w, int n, int lane, int code) {
        int[][] m = of(w, n), c = new int[n][];
        for (int i = 0; i < n; i++) c[i] = i == lane ? new int[]{code} : java.util.Arrays.stream(m[i]).filter(x -> x != code).toArray();
        Config.now.wiiLanes.put(key(w, n), c);
    }
    public static void reset(Remote.Way w, int n) { Config.now.wiiLanes.remove(key(w, n)); }
    public static void lanes(boolean[] b, int n) {
        for (Map.Entry<Remote, Held> e : DOWN.entrySet()) { int[][] m = of(e.getKey().way(Config.now.wiiHold), n); for (int i = 0; i < n && i < b.length && i < m.length; i++) for (int c : m[i]) if (e.getValue().now.contains(c)) b[i] = true; }
    }
    private static boolean used(int[][] m, int c) { for (int[] l : m) for (int x : l) if (x == c) return true; return false; }
    /** Overdrive: its button, unless that one is a lane, or shaking it. */
    public static boolean boost(int n) {
        for (Map.Entry<Remote, Held> e : DOWN.entrySet()) {
            Remote.Way w = e.getKey().way(Config.now.wiiHold);
            int[][] m = of(w, n);
            for (int c : e.getValue().now) {
                if (e.getValue().before.contains(c) || used(m, c)) continue;
                if (Remote.means(w, c) == Remote.BOOST) return true;
                if (c >= Remote.SWING && c < Remote.TILT && Config.now.wiiShake) { long now = System.nanoTime(); boolean twice = shaken && now - shakenAt < 600_000_000L; shaken = !twice; shakenAt = now; if (twice) return true; }
            }
        }
        return false;
    }
    // ---------------------------------------------------------------- pointing with them

    public static void aim(boolean on) { for (Remote r : ALL) r.aim(on); }
    /** How far they turned since the last time, in degrees to the right and up, or null when none of them can tell. */
    public static double[] turned() { double[] o = null; for (Remote r : ALL) { double[] d = r.turned(); if (!r.gyro()) continue; if (o == null) o = new double[2]; o[0] += d[0]; o[1] += d[1]; } return o; }
    /** everything that isn't a direction, a pause or a swing shoots */
    private static boolean trigger(int c) { return c < Remote.SWING && !(c >= Remote.UP && c <= Remote.RIGHT) && c != Remote.PLUS && c != Remote.MINUS && c != Remote.HOME && !Remote.name(c).matches("(?i).*(stick|left|right|up|down|\\+|-).*"); }
    /** What was pressed just now: 1 = a shot, 2 = back to the middle, 4 = Overdrive. */
    public static int fire() {
        int o = 0;
        for (Held h : DOWN.values()) for (int c : h.now) if (!h.before.contains(c)) o |= trigger(c) ? 1 : c >= Remote.UP && c <= Remote.RIGHT ? 2 : c == Remote.MINUS ? 4 : 0;
        return o;
    }
    public static boolean firing() { for (Held h : DOWN.values()) for (int c : h.now) if (trigger(c)) return true; return false; }
    private Wii() {}
}
