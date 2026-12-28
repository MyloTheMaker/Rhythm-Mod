package dev.rhythmmod.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Who is playing what right now, and what their body is doing. Also for players who are only being watched. */
public final class Performers {
    private static final String[] DIRS = {"left", "down", "up", "right"};
    private static final class Move { String clip; int lane; long start; boolean held; long letGo; }

    public static final class P {
        public final String instrument;
        final double bpm;
        final int lanes;
        final long since = System.nanoTime();
        final List<Move> moves = new ArrayList<>();
        String end;
        long endAt, frame;
        int flip;
        Anim.Pose pose = new Anim.Pose();
        P(String instrument, double bpm, int lanes) { this.instrument = instrument; this.bpm = bpm; this.lanes = lanes; }
    }

    private static final Map<UUID, P> ALL = new HashMap<>();
    public static P of(UUID u) { return ALL.isEmpty() ? null : ALL.get(u); }
    static void start(UUID u, String instrument, double bpm, int lanes) { ALL.put(u, new P(instrument, bpm, Math.max(1, lanes))); }
    static void stop(UUID u) { ALL.remove(u); }
    static void clear() { ALL.clear(); }

    /** Which arrow a lane is: with more than four, the outer ones are left and right and the rest take turns. */
    static int dir(int lane, int lanes) {
        int[][] d = {{0, 1, 2, 3}, {0, 1, 2, 2, 3}, {0, 1, 3, 0, 2, 3}, {0, 1, 3, 2, 0, 2, 3}, {0, 1, 2, 3, 0, 1, 2, 3}, {0, 1, 2, 3, 2, 0, 1, 2, 3}};
        return lanes < 4 || lanes > 9 ? lane & 3 : d[lanes - 4][Math.max(0, Math.min(lanes - 1, lane))];
    }

    static void hit(UUID u, int lane, boolean hold) {
        P p = of(u);
        if (p == null) return;
        Move m = new Move();
        m.lane = lane;
        m.clip = DIRS[dir(lane, p.lanes)];
        if (p.flip++ % 2 == 1 && Anim.of(p.instrument).clips.containsKey(m.clip + "_b")) m.clip += "_b";
        m.start = System.nanoTime();
        m.held = hold;
        p.moves.add(m);
        if (p.moves.size() > 6) p.moves.remove(0);
    }
    static void release(UUID u, int lane) { P p = of(u); if (p != null) for (Move m : p.moves) if (m.lane == lane && m.held) { m.held = false; m.letGo = System.nanoTime(); } }
    static void miss(UUID u) { P p = of(u); if (p == null) return; Move m = new Move(); m.clip = "miss"; m.lane = -1; m.start = System.nanoTime(); p.moves.add(m); }
    static void end(UUID u, String how) { P p = of(u); if (p != null) { p.end = how; p.endAt = System.nanoTime(); p.moves.clear(); } }

    /** The pose for this frame. */
    static Anim.Pose pose(P p, double beat) {
        long now = System.nanoTime();
        if (now - p.frame < 1_000_000) return p.pose;
        p.frame = now;
        Anim a = Anim.of(p.instrument);
        Anim.Pose o = new Anim.Pose();
        Anim.Clip idle = a.clips.get("idle");
        if (Double.isNaN(beat)) beat = (now - p.since) / 60e9 * p.bpm;
        if (idle != null) o.mix(idle, (float) ((beat % idle.length + idle.length) % idle.length), 1);
        p.moves.removeIf(m -> {
            Anim.Clip c = a.clips.get(m.clip);
            if (c == null) return true;
            float t = (now - m.start) / 1e9f, peak = Math.min(.12f, c.length * .4f);
            if (m.held && t < 30) t = Math.min(t, peak);
            else if (m.letGo > 0) t = Math.min(peak, (m.letGo - m.start) / 1e9f) + (now - m.letGo) / 1e9f;
            if (t > c.length) return true;
            o.mix(c, t, Math.min(1, (now - m.start) / 3.5e7f) * Math.min(1, (c.length - t) / .13f));
            return false;
        });
        if (p.end != null) { Anim.Clip c = a.clips.get(p.end); if (c != null) { float t = (now - p.endAt) / 1e9f; o.mix(c, Math.min(t, c.length), Math.min(1, t / .2f)); } }
        return p.pose = o;
    }
    private Performers() {}
}
