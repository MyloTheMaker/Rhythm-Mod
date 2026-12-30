package dev.rhythmmod.song;

import dev.rhythmmod.lights.*;
import dev.rhythmmod.wii.Remote;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** A made-up Wii Remote that answers like the real one, and made-up keyboards. */
public final class DeviceTests {
    static void ok(boolean b, String s) { SongTests.ok(b, s); }
    /** Its registers and reports, as wiibrew.org describes them. */
    public static class Fake implements Remote.Link {
        public final LinkedBlockingQueue<byte[]> out = new LinkedBlockingQueue<>();
        byte[] id = null, data = new byte[16];
        int mode = 0x30, b1, b2, ax = 128, ay = 128, az = 154, led;
        boolean plain55, plain, closed;
        /** a MotionPlus: 0 = none, 1 = asleep, 2 = awake; how it lets a Nunchuk through; how fast it turns: right, roll left, up, in degrees a second */
        public int plus, through; public double[] turn = new double[3]; boolean turnNow; int zero = 8110; /* a bit off from what it was told in the factory */
        byte[] turning() {
            int[] v = new int[3]; boolean[] fine = new boolean[3];
            for (int i = 0; i < 3; i++) { fine[i] = Math.abs(turn[i]) < 250; v[i] = (int) Math.round(zero + turn[i] * 4352 / (fine[i] ? 270 : 1200)); }
            return Arrays.copyOf(bytes(v[0] & 255, v[1] & 255, v[2] & 255, v[0] >> 8 << 2 | (fine[0] ? 2 : 0) | (fine[2] ? 1 : 0), v[1] >> 8 << 2 | (fine[1] ? 2 : 0) | (id != null ? 1 : 0), v[2] >> 8 << 2 | 2), 16);
        }
        void plug(int... v) { id = v.length == 0 ? null : bytes(v); plain55 = plain = false; mode = 0; Arrays.fill(data, (byte) 0xFF); status(); }
        static byte[] bytes(int... v) { byte[] b = new byte[v.length]; for (int i = 0; i < v.length; i++) b[i] = (byte) v[i]; return b; }
        void status() { out.add(bytes(0x20, b1, b2, id == null && plus != 2 ? 0x10 : 0x12, 0, 0, 0x90)); }
        public void send() {
            byte[] r = new byte[22];
            r[0] = (byte) mode; r[1] = (byte) b1; r[2] = (byte) b2;
            int at = mode == 0x34 ? 3 : 6;
            if (mode != 0x34) { r[3] = (byte) ax; r[4] = (byte) ay; r[5] = (byte) az; }
            if (plus == 2 && mode == 0x35) { turnNow = !turnNow; byte[] m = turning(); if (through == 5 && id != null && turnNow) { m = data.clone(); m[5] = (byte) ((data[5] & 3) << 2 | 0x50); } System.arraycopy(m, 0, r, 6, 16); }
            else if (mode >= 0x34) for (int i = 0; i < 16; i++) r[at + i] = plain ? i < data.length ? data[i] : 0 : (byte) (i * 37 + 11); // scrambled until it's told not to
            if (mode != 0) out.add(r);
        }
        @Override public byte[] read(int ms) throws IOException { if (closed) throw new IOException("closed"); try { return out.poll(Math.min(ms, 20), TimeUnit.MILLISECONDS); } catch (InterruptedException e) { throw new IOException(e); } }
        @Override public void write(byte[] w) {
            int k = w[0];
            if (k == 0x15) status();
            if (k == 0x11) led = w[1] & 0xF0;
            if (k == 0x12) mode = w[2] & 255;
            if (k == 0x16 && (w[2] & 255) == 0xA6) { boolean here = plus == 1; int a = w[4] & 255; out.add(bytes(0x22, b1, b2, 0x16, here ? 0 : 7)); if (here && a == 0xFE) { through = w[6]; plus = 2; plain = plain55 = false; mode = 0; status(); } return; }
            if (k == 0x16 && plus == 2) { out.add(bytes(0x22, b1, b2, 0x16, 0)); if ((w[4] & 255) == 0xF0) { plus = 1; mode = 0; status(); } return; }
            if (k == 0x17 && plus == 2 && w[4] == 0x20) for (int i = 0; i < 2; i++) { // its own numbers: 16 bits each, the fast ones first
                byte[] r = new byte[22]; r[0] = 0x21; r[3] = (byte) 0xF0; r[5] = (byte) (0x20 + i * 16);
                for (int a = 0; a < 3; a++) { int z = 8063 * 4, m = z + 4352 * 4; r[6 + a * 2] = (byte) (z >> 8); r[7 + a * 2] = (byte) z; r[12 + a * 2] = (byte) (m >> 8); r[13 + a * 2] = (byte) m; }
                r[18] = (byte) (i == 0 ? 200 : 45); out.add(r); if (i == 1) return;
            }
            if (k == 0x17 && ((w[2] & 255) == 0xA6 || plus == 2)) { byte[] r = new byte[22]; r[0] = 0x21; r[4] = w[3]; r[5] = w[4]; boolean good = (w[2] & 255) == 0xA6 ? plus == 1 : true; r[3] = (byte) (good ? 0x50 : 0x57); if (plus == 2) System.arraycopy(bytes(0, 0, 0xA4, 0x20, through, 5), 0, r, 6, 6); out.add(r); return; }
            if (k == 0x16) { int a = w[4] & 255, v = w[6] & 255; boolean good = id != null && (w[1] & 4) != 0 && (w[2] & 255) == 0xA4; if (good && a == 0xF0) plain55 = v == 0x55; if (good && a == 0xFB) plain = plain55 && v == 0; if (good && a == 0xFE) id[4] = (byte) v; out.add(bytes(0x22, b1, b2, 0x16, good ? 0 : 7)); }
            if (k == 0x17) { byte[] r = new byte[22]; r[0] = 0x21; r[3] = (byte) (id == null ? 0x57 : 0x50); r[4] = w[3]; r[5] = w[4]; if (id != null) System.arraycopy(plain ? id : new byte[]{9, 8, 7, 6, 5, 4}, 0, r, 6, 6); out.add(r); }
        }
        public void press(int b) { b2 = b; }
        public void plugged() { data = Arrays.copyOf(bytes(128, 128, 0, 0, 0, 255), 16); plug(0, 0, 0xA4, 0x20, 0, 0); data = Arrays.copyOf(bytes(128, 128, 0, 0, 0, 255), 16); }
        @Override public void close() { closed = true; }
    }
    private static Remote r; private static Fake f;
    private static void settle() throws Exception { for (int i = 0; i < 40 && !f.out.isEmpty(); i++) Thread.sleep(5); Thread.sleep(25); }
    private static String now() throws Exception { r.take(); f.send(); settle(); StringBuilder s = new StringBuilder(); for (int c : r.down()) s.append(s.isEmpty() ? "" : ",").append(Remote.name(c)); return s.toString(); }
    private static void is(String want, String what) throws Exception { String n = now(); ok(n.equals(want), what + ": " + n); }
    private static void data(int... v) { f.data = Arrays.copyOf(Fake.bytes(v), 16); }

    /** lets the remote talk for a while, a hundred times a second */
    private static double run(int ms) throws Exception { long a = System.nanoTime(); while (System.nanoTime() - a < ms * 1000000L) { f.send(); Thread.sleep(8); } return (System.nanoTime() - a) / 1e9; }
    static void wii() throws Exception {
        f = new Fake(); r = new Remote(f, 1);
        Thread t = new Thread(r::run); t.setDaemon(true); t.start();
        settle();
        ok(r.alive && r.battery == 72 && f.mode == 0x31 && f.led == 0x20, "a remote says hello: battery " + r.battery + ", mode " + f.mode);
        is("", "nothing pressed");
        String[] a = {"D-pad left", "D-pad right", "D-pad down", "D-pad up", "+"}, b = {"2", "1", "B", "A", "-", null, null, "Home"};
        for (int i = 0; i < 5; i++) { f.b1 = 1 << i; is(a[i], "button"); } f.b1 = 0x60; is("", "the bits that belong to the movement aren't buttons"); f.b1 = 0;
        for (int i = 0; i < 8; i++) if (b[i] != null) { f.b2 = 1 << i; is(b[i], "button"); } f.b2 = 0x60; is("", "nor these"); f.b2 = 0;
        // short presses aren't lost
        r.take(); f.b2 = 1; f.send(); f.b2 = 0; f.send(); settle(); ok(r.take().contains(Remote.TWO) && r.take().isEmpty(), "a press that's over already still counts once");
        f.ax = 250; f.send(); settle(); ok(r.take().contains(Remote.SWING + 1), "a swing"); f.ax = 128; Thread.sleep(120); is("", "and it's over");
        f.plug(0, 0, 0xA4, 0x20, 0, 0); settle(); Thread.sleep(60);
        data(128, 127, 0x80, 0x80, 0x80, 0xFF); now(); ok(r.ext == Remote.Ext.NUNCHUK, "a Nunchuk: " + r.ext);
        is("", "at rest"); data(30, 127, 0, 0, 0, 0xFD); is("C,Stick left", "Nunchuk C and left"); data(128, 220, 0, 0, 0, 0xFE); f.b2 = 8; is("A,Z,Stick up", "Nunchuk Z and up, with A"); f.b2 = 0;
        ok(r.way("sideways") == Remote.Way.NUNCHUK, "held with a Nunchuk");
        f.plug(1, 0, 0xA4, 0x20, 3, 1); settle(); Thread.sleep(60);
        data(0xA0, 0x20, 0x10, 0, 0xFF, 0xFF); now(); ok(r.ext == Remote.Ext.CLASSIC && f.id[4] == 1, "a newer Classic Controller, told to use the plain format");
        is("", "at rest"); data(0xA0, 0x20, 0x10, 0, 0xFF, 0xEF); is("a", "Classic a"); data(0xA0, 0x20, 0x10, 0, 0xBF, 0xBF); is("b,D-pad down", "b and down"); data(0xA0 | 0x3F, 0x20, 0x10, 0, 0xFF, 0xFF); is("Stick right", "left stick");
        data(0x20, 0x20, 0x10, 0, 0xDF, 0x7F); is("L,ZL,R-stick left", "shoulders and right stick");
        f.plug(0, 0, 0xA4, 0x20, 1, 3); settle(); Thread.sleep(60);
        data(32, 32, 15, 15, 0xFF, 0xFF); now(); ok(r.ext == Remote.Ext.GUITAR, "a guitar"); is("", "at rest");
        data(32, 32, 15, 15, 0xBF, 0xEF); is("Green,Strum down", "green and strum"); data(32, 32, 15, 15, 0xFF, 0x7E); is("Orange,Strum up", "orange, the other way"); data(32, 32, 15, 15, 0xFF, 0x97); is("Red,Yellow,Blue", "a chord");
        f.ay = 154; f.az = 128; data(32, 32, 15, 15, 0xFF, 0xFF); now(); Thread.sleep(150); now(); is("Tilt", "neck up"); f.ay = 128; f.az = 154;
        f.plug(1, 0, 0xA4, 0x20, 1, 3); settle(); Thread.sleep(60);
        data(32, 32, 255, 255, 0xFF, 0xFF); now(); ok(r.ext == Remote.Ext.DRUMS, "drums");
        String[] d = {"Pedal", "Blue pad", "Green pad", "Yellow cymbal", "Red pad", "Orange cymbal"}; for (int i = 0; i < 6; i++) { data(32, 32, 255, 255, 0xFF, ~(4 << i)); is(d[i], "drum"); }
        f.plug(0, 0, 0xA4, 0x20, 1, 0x11); settle(); Thread.sleep(60);
        data(255, 255, 255, 255, 255, 255); now(); ok(r.ext == Remote.Ext.TAIKO, "a Taiko drum"); data(255, 255, 255, 255, 255, 0xBF); is("Left drum", "drum"); data(0, 0, 0, 0, 0, 0xF7); is("Right rim", "rim");
        Thread.sleep(260); f.mode = 0x30; f.send(); settle(); ok(f.mode == 0x35, "another program changed what it sends, we change it back");
        f.plug(); settle(); is("", "unplugged"); ok(r.ext == Remote.Ext.NONE && f.mode == 0x31, "back to a plain remote");
        f.plug(0, 0, 0xA4, 0x20, 1, 0x20); settle(); Thread.sleep(60);
        data(0, 8, 0, 8, 0, 8, 0, 8, 0xFF, 0xFF, 0xFF); now(); ok(r.ext == Remote.Ext.PRO && f.mode == 0x34, "a Wii U Pro Controller"); is("", "at rest"); data(0xB8, 0xB, 0, 8, 0, 8, 0, 8, 0xFF, 0xF7, 0xFF); is("x,Stick right", "Pro x and right");
        for (Remote.Way w : Remote.Way.values()) for (int n : new int[]{2, 4, 5, 6, 7, 8, 9}) { Set<Integer> u = new HashSet<>(); int count = 0, empty = 0; for (int[] l : Remote.lanes(w, n)) { if (l.length == 0) empty++; for (int c : l) { u.add(c); count++; } } ok(u.size() == count && empty == 0 && Remote.lanes(w, n).length == n, w + " with " + n + " lanes"); }
        // aiming
        f.plug(); settle(); r.aim(true); run(1400); ok(r.noGyro() && !r.gyro(), "no MotionPlus in this one");
        f.ax = 128 - 13; f.az = 128 + 23; run(500); double[] tilt = r.tilt(); ok(tilt[0] < -20 && Math.abs(tilt[1]) < 5, "tilted to the left instead: " + tilt[0]); f.ax = 128; f.az = 154; run(400);
        r.aim(false); run(300); f.plus = 1; r.aim(true); run(1500); ok(r.gyro() && f.plus == 2 && f.through == 4 && r.ext == Remote.Ext.NONE, "a MotionPlus wakes up");
        run(700); r.turned(); run(500); double[] go = r.turned(); ok(Math.abs(go[0]) < .5 && Math.abs(go[1]) < .5, "it lies still: " + go[0] + " " + go[1]);
        f.turn = new double[]{40, 0, 0}; double sec = run(500); f.turn = new double[3]; run(60); go = r.turned(); ok(Math.abs(go[0] - 40 * sec) < 5 && Math.abs(go[1]) < 1.5, "turned right by " + 40 * sec + ": " + go[0] + " " + go[1]);
        f.turn = new double[]{0, 0, 400}; sec = run(200); f.turn = new double[3]; run(60); go = r.turned(); ok(Math.abs(go[1] - 400 * sec) < 25 && Math.abs(go[0]) < 3, "a fast turn up by " + 400 * sec + ": " + go[1]);
        f.ax = 128 - 26; f.az = 128; run(600); r.turned(); f.turn = new double[]{40, 0, 0}; run(300); f.turn = new double[3]; run(60); go = r.turned(); ok(go[1] > 6 && Math.abs(go[0]) < 3, "rolled on its left side, its right is up: " + go[0] + " " + go[1]); f.ax = 128; f.az = 154; run(500);
        f.b2 = 4; run(60); ok(r.down().equals(List.of(Remote.B)), "buttons still work: " + r.down()); f.b2 = 0; run(60);
        f.id = Fake.bytes(0, 0, 0xA4, 0x20, 0, 0); data(128, 128, 0, 0, 0, 0xFF); run(3600); ok(r.gyro() && f.through == 5 && r.ext == Remote.Ext.NUNCHUK, "a Nunchuk is plugged into it: " + r.ext + " " + r.gyro() + " " + f.through);
        data(30, 128, 0, 0, 0, 0xFE); run(100); ok(r.down().equals(List.of(Remote.Z, Remote.NL)), "and comes through: " + r.down()); r.turned(); f.turn = new double[]{-40, 0, 0}; run(300); go = r.turned(); ok(go[0] < -7, "while it turns left: " + go[0]); f.turn = new double[3];
        r.aim(false); run(1500); ok(!r.gyro() && f.plus == 1 && r.ext == Remote.Ext.NUNCHUK, "and back to sleep: " + r.ext); data(128, 128, 0, 0, 0, 0xFD); run(100); ok(r.down().equals(List.of(Remote.C)), "the Nunchuk still works: " + r.down());
        r.close(); t.join(1000); ok(!t.isAlive(), "and gone");
    }

    private static void str(ByteBuffer b, String s) { byte[] t = (s + "\0").getBytes(); b.putShort((short) t.length).put(t); }
    static void lights() throws Exception {
        List<String> names = new ArrayList<>(Board.NAMES.keySet()); names.add("Logo");
        List<int[]> got = Collections.synchronizedList(new ArrayList<>()); List<Integer> kinds = Collections.synchronizedList(new ArrayList<>());
        ServerSocket s = new ServerSocket(0, 5, InetAddress.getLoopbackAddress());
        Thread t = new Thread(() -> { try (Socket c = s.accept()) {
            var in = new DataInputStream(c.getInputStream()); var out = c.getOutputStream();
            while (true) {
                byte[] h = new byte[16]; in.readFully(h); ByteBuffer q = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN); int dev = q.getInt(4), k = q.getInt(8); byte[] d = new byte[q.getInt(12)]; in.readFully(d);
                kinds.add(k);
                ByteBuffer b = ByteBuffer.allocate(20000).order(ByteOrder.LITTLE_ENDIAN);
                if (k == 0) b.putInt(2);
                if (k == 1) {
                    b.putInt(0).putInt(dev == 0 ? 2 : 5); for (String x : new String[]{dev == 0 ? "A graphics card" : "Test Board", "what", "1", "", "USB"}) str(b, x);
                    b.putShort((short) 2).putInt(1); for (int i = 0; i < 2; i++) { str(b, i == 0 ? "Direct" : "Rainbow"); for (int j = 0; j < 9; j++) b.putInt(j); b.putShort((short) 1).putInt(7); }
                    b.putShort((short) 1); str(b, "Keyboard"); b.putInt(2).putInt(1).putInt(1).putInt(1).putShort((short) 12).putInt(1).putInt(1).putInt(0);
                    List<String> l = dev == 0 ? List.of("GPU") : names; b.putShort((short) l.size()); for (String x : l) { str(b, x); b.putInt(0); } b.putShort((short) l.size()); for (String x : l) b.putInt(0x112233);
                    b.putInt(0, b.position());
                }
                if (k == 1050) { ByteBuffer z = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN); int[] col = new int[z.getShort(4)]; for (int i = 0; i < col.length; i++) col[i] = (d[6 + i * 4] & 255) << 16 | (d[7 + i * 4] & 255) << 8 | d[8 + i * 4] & 255; if (z.getInt(0) == d.length && dev == 1) got.add(col); }
                if (b.position() > 0) { ByteBuffer a = ByteBuffer.allocate(16 + b.position()).order(ByteOrder.LITTLE_ENDIAN); a.put("ORGB".getBytes()).putInt(dev).putInt(k).putInt(b.position()).put(b.array(), 0, b.position()); out.write(a.array()); }
            }
        } catch (IOException e) { /* done */ } });
        t.setDaemon(true); t.start();
        Board o = new OpenRgb(s.getLocalPort());
        ok(o.name().equals("Test Board"), "OpenRGB finds the keyboard: " + o.name());
        Map<Integer, Integer> m = new HashMap<>(); for (int k : Board.PLACES.keySet()) m.put(k, 0x010203); m.put(68, 0xFF8040);
        o.show(m); o.close(); t.join(2000);
        ok(got.size() == 2 && got.get(0)[names.indexOf("Key: D")] == 0xFF8040 && got.get(0)[names.indexOf("Key: Space")] == 0x010203 && got.get(1)[0] == 0x332211, "the right keys get the right colours, and the old ones back");
        ok(kinds.contains(1100) && kinds.get(kinds.size() - 1) == 1101, "and its own effect again: " + kinds);
        ok(Board.PLACES.values().stream().map(Arrays::toString).distinct().count() == Board.PLACES.size(), "every key has a place of its own");

        List<String> asked = Collections.synchronizedList(new ArrayList<>());
        var web = com.sun.net.httpserver.HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        int port = web.getAddress().getPort();
        web.createContext("/", x -> { String body = new String(x.getRequestBody().readAllBytes()); asked.add(x.getRequestMethod() + " " + x.getRequestURI() + " " + body); byte[] a = (x.getRequestMethod().equals("POST") ? "{\"sessionid\":1,\"uri\":\"http://localhost:" + port + "/chromasdk\"}" : "{\"result\":0}").getBytes(); x.sendResponseHeaders(200, a.length); x.getResponseBody().write(a); x.close(); });
        web.start();
        Board c = new Chroma(port); c.show(m); c.close(); web.stop(0);
        ok(asked.size() == 3 && asked.get(1).startsWith("PUT /chromasdk/keyboard") && asked.get(2).startsWith("DELETE /chromasdk"), "Chroma: " + asked.size() + " calls");
        var g = com.google.gson.JsonParser.parseString(asked.get(1).substring(asked.get(1).indexOf('{'))).getAsJsonObject().getAsJsonArray("param");
        ok(g.size() == 6 && g.get(0).getAsJsonArray().size() == 22 && g.get(3).getAsJsonArray().get(4).getAsInt() == 0x4080FF, "D is where Razer has it, colours the other way round");
    }
}
