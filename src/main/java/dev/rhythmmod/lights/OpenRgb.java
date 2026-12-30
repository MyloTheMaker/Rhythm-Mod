package dev.rhythmmod.lights;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Keyboards of nearly any brand, through the OpenRGB program: its SDK server has to be on. Speaks the oldest version of its language, which every version of it understands. */
public final class OpenRgb implements Board {
    private static final int KEYBOARD = 5;
    /** one keyboard: which key each light is (-1 = something else), where that is, and how it was before */
    private static final class Dev { int id, mode; String name; int[] keys; float[] spot; byte[] was; int[] colors; }
    private final Socket s = new Socket();
    private final DataInputStream in;
    private final OutputStream out;
    private final List<Dev> devs = new ArrayList<>();
    private boolean set;

    public OpenRgb(int port) throws IOException {
        try {
            s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 400);
            s.setSoTimeout(3000);
            s.setTcpNoDelay(true);
            in = new DataInputStream(s.getInputStream());
            out = s.getOutputStream();
            send(0, 50, "Encore Edition\0".getBytes(StandardCharsets.US_ASCII));
            send(0, 0, new byte[0]);
            int n = answer(0).getInt();
            for (int i = 0; i < n && i < 64; i++) { send(i, 1, new byte[0]); Dev d = read(answer(1), i); if (d != null) devs.add(d); }
            if (devs.isEmpty()) throw new IOException("OpenRGB is running but doesn't know a keyboard with lights");
        } catch (IOException | RuntimeException e) { try { s.close(); } catch (IOException x) { /* it's closed */ } throw e instanceof IOException i ? i : new IOException(e.toString()); }
    }
    @Override public String name() { return devs.get(0).name + (devs.size() > 1 ? " and " + (devs.size() - 1) + " more" : ""); }

    private void send(int dev, int kind, byte[] data) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(16 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put("ORGB".getBytes(StandardCharsets.US_ASCII)).putInt(dev).putInt(kind).putInt(data.length).put(data);
        out.write(b.array());
        out.flush();
    }
    private ByteBuffer answer(int kind) throws IOException {
        for (int tries = 0; tries < 50; tries++) {
            byte[] h = new byte[16];
            in.readFully(h);
            ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
            if (h[0] != 'O' || h[1] != 'R' || h[2] != 'G' || h[3] != 'B') throw new IOException("that isn't OpenRGB");
            int k = b.getInt(8), n = b.getInt(12);
            if (n < 0 || n > 4 << 20) throw new IOException("a strange answer");
            byte[] d = new byte[n];
            in.readFully(d);
            if (k == kind) return ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        }
        throw new IOException("no answer");
    }
    private static String text(ByteBuffer b) { byte[] t = new byte[b.getShort() & 0xFFFF]; b.get(t); int n = t.length; while (n > 0 && t[n - 1] == 0) n--; return new String(t, 0, n, StandardCharsets.UTF_8); }
    private static void skip(ByteBuffer b, int n) { b.position(b.position() + n); }

    private static Dev read(ByteBuffer b, int id) {
        b.getInt();
        Dev d = new Dev();
        d.id = id;
        int type = b.getInt();
        d.name = text(b);
        for (int i = 0; i < 4; i++) text(b); // what it is, its version, serial number, and where it's plugged in
        int modes = b.getShort() & 0xFFFF;
        d.mode = b.getInt();
        for (int i = 0; i < modes; i++) {
            int from = b.position();
            text(b);
            skip(b, 9 * 4); // value, flags, speeds, colours, and which it is now
            skip(b, (b.getShort() & 0xFFFF) * 4);
            if (i == d.mode) { d.was = new byte[b.position() - from]; b.get(from, d.was); }
        }
        int zones = b.getShort() & 0xFFFF;
        for (int i = 0; i < zones; i++) { text(b); skip(b, 16); skip(b, b.getShort() & 0xFFFF); }
        d.keys = new int[b.getShort() & 0xFFFF];
        d.spot = new float[d.keys.length];
        int known = 0;
        for (int i = 0; i < d.keys.length; i++) { Integer k = NAMES.get(text(b)); b.getInt(); d.keys[i] = k == null ? -1 : k; if (k != null) known++; }
        d.colors = new int[b.getShort() & 0xFFFF];
        for (int i = 0; i < d.colors.length; i++) d.colors[i] = b.getInt();
        return type == KEYBOARD && d.keys.length > 0 ? d : null;
    }

    @Override public void show(Map<Integer, Integer> keys) throws IOException {
        for (Dev d : devs) {
            if (!set) send(d.id, 1100, new byte[0]); // we say what every light does
            ByteBuffer b = ByteBuffer.allocate(6 + d.keys.length * 4).order(ByteOrder.LITTLE_ENDIAN);
            b.putInt(b.capacity()).putShort((short) d.keys.length);
            // keyboards that only have a few zones get the colours from left to right
            int[] some = null;
            for (int i = 0; i < d.keys.length; i++) {
                Integer c = keys.get(d.keys[i]);
                if (c == null) { if (some == null) some = spread(keys); c = some[Math.min(some.length - 1, i * some.length / d.keys.length)]; }
                b.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) (int) c).put((byte) 0);
            }
            send(d.id, 1050, b.array());
        }
        set = true;
        while (in.available() > 0) { // it says when keyboards come and go: then start over
            byte[] h = new byte[16];
            in.readFully(h);
            ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
            in.skipNBytes(Math.max(0, b.getInt(12)));
            if (b.getInt(8) == 100) throw new IOException("the list of keyboards changed");
        }
    }
    /** The brightest colour of each third or so of the keyboard. */
    private static int[] spread(Map<Integer, Integer> keys) {
        int[] out = new int[8], best = new int[8];
        for (Map.Entry<Integer, Integer> e : keys.entrySet()) { int[] at = PLACES.get(e.getKey()); if (at == null) continue; int q = Math.min(7, at[1] * 8 / 18), c = e.getValue(), v = (c >> 16 & 255) + (c >> 8 & 255) + (c & 255); if (v > best[q]) { best[q] = v; out[q] = c; } }
        return out;
    }
    @Override public void close() {
        try {
            if (set) for (Dev d : devs) {
                ByteBuffer c = ByteBuffer.allocate(6 + d.colors.length * 4).order(ByteOrder.LITTLE_ENDIAN);
                c.putInt(c.capacity()).putShort((short) d.colors.length);
                for (int v : d.colors) c.putInt(v);
                send(d.id, 1050, c.array());
                if (d.was != null) { ByteBuffer b = ByteBuffer.allocate(8 + d.was.length).order(ByteOrder.LITTLE_ENDIAN); b.putInt(b.capacity()).putInt(d.mode).put(d.was); send(d.id, 1101, b.array()); }
            }
        } catch (IOException e) { /* it's gone already */ }
        try { s.close(); } catch (IOException e) { /* fine */ }
    }
}
