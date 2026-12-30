package dev.rhythmmod.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Who is playing what right now, and what their body is doing. Also for players who are only being watched. */
public final class Performers {
    private static final String[] DIRS = {"left", "down", "up", "right", "middle"};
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
        /** colour of the energy running over them, 0 = none, and since when */
        int aura;
        long auraAt;
        PoseSet style = new PoseSet();
        /** the pose editor: hold this pose */
        String fixed;
        /** the animator: at this moment of it (NaN = where the pose shows best) */
        float fixedAt = Float.NaN;
        Anim.Pose pose = new Anim.Pose();
        P(String instrument, double bpm, int lanes) { this.instrument = instrument; this.bpm = bpm; this.lanes = lanes; }
    }

    private static final Map<UUID, P> ALL = new HashMap<>();
    public static P of(UUID u) { return ALL.isEmpty() ? null : ALL.get(u); }
    static P start(UUID u, String instrument, double bpm, int lanes, PoseSet style) { P p = new P(instrument, bpm, Math.max(1, lanes)); p.style = style; ALL.put(u, p); return p; }
    static void stop(UUID u) { ALL.remove(u); }
    static void clear() { ALL.clear(); }

    /** Which arrow a lane is: with more than four, the outer ones are left and right and the rest take turns. 4 = the star in the middle */
    public static int dir(int lane, int lanes) {
        int[][] d = {{0, 1, 2, 3}, {0, 1, 4, 2, 3}, {0, 1, 3, 0, 2, 3}, {0, 1, 3, 4, 0, 2, 3}, {0, 1, 2, 3, 0, 1, 2, 3}, {0, 1, 2, 3, 4, 0, 1, 2, 3}};
        if (lanes == 2) return lane == 0 ? 0 : 3;
        return lanes < 4 || lanes > 9 ? lane & 3 : d[lanes - 4][Math.max(0, Math.min(lanes - 1, lane))];
    }

    /** The moment of a clip that shows its pose best. */
    static float peak(String name, Anim.Clip c) { return Math.min(c.length, switch (name) { case "miss" -> .06f; case "win" -> 1.6f; case "lose" -> .8f; default -> .1f; }); }

    static void aura(UUID u, int c) { P p = of(u); if (p != null && p.aura != c) { p.aura = c; p.auraAt = System.nanoTime(); } }
    /** One of the poses by name, just once. */
    static void pose(UUID u, String clip) { P p = of(u); if (p == null || !Anim.of(p.instrument).clips.containsKey(clip)) return; Move m = new Move(); m.clip = clip; m.lane = -1; m.start = System.nanoTime(); p.moves.add(m); if (p.moves.size() > 6) p.moves.remove(0); }

    static void hit(UUID u, int lane, boolean hold) { hit(u, lane, hold, false); }
    /** other = the other version of the pose, whichever's turn it is */
    static void hit(UUID u, int lane, boolean hold, boolean other) {
        P p = of(u);
        if (p == null) return;
        if (other) p.flip = 1;
        Move m = new Move();
        m.lane = lane;
        m.clip = DIRS[dir(lane, p.lanes)];
        if (!Anim.of(p.instrument).clips.containsKey(m.clip)) m.clip = "up";
        if (p.flip++ % 2 == 1 && Anim.of(p.instrument).clips.containsKey(m.clip + "_b")) m.clip += "_b";
        m.start = System.nanoTime();
        m.held = hold;
        p.moves.add(m);
        if (p.moves.size() > 6) p.moves.remove(0);
    }
    static void release(UUID u, int lane) { P p = of(u); if (p != null) for (Move m : p.moves) if (m.lane == lane && m.held) { m.held = false; m.letGo = System.nanoTime(); } }
    static void miss(UUID u) { P p = of(u); if (p == null) return; Move m = new Move(); m.clip = "miss"; m.lane = -1; m.start = System.nanoTime(); p.moves.add(m); }
    static void end(UUID u, String how) { P p = of(u); if (p != null) { p.end = how; p.endAt = System.nanoTime(); p.moves.clear(); } }

    private static float wrap(double b, float len) { return (float) ((b % len + len) % len); }
    /** One moment of one pose, on top of the body between notes. */
    static Anim.Pose still(Anim a, PoseSet s, String pose, float at) {
        Anim.Pose o = new Anim.Pose();
        Anim.Clip idle = a.clips.get("idle"), c = a.clips.get(pose);
        boolean self = pose.equals("idle");
        if (idle != null) o.mix(idle, self ? wrap(at, idle.length) : 0, self ? at : 0, 1, s, "idle");
        if (c != null && !self) o.mix(c, Math.min(at, c.length), at, 1, s, pose);
        return o;
    }

    /** The pose for this frame. */
    static Anim.Pose pose(P p, double beat) {
        long now = System.nanoTime();
        if (now - p.frame < 1_000_000) return p.pose;
        p.frame = now;
        Anim a = Anim.of(p.instrument);
        Anim.Pose o = new Anim.Pose();
        Anim.Clip idle = a.clips.get("idle");
        if (Double.isNaN(beat)) beat = (now - p.since) / 60e9 * p.bpm;
        if (p.fixed != null) {
            Anim.Clip c = a.clips.get(p.fixed);
            return p.pose = still(a, p.style, p.fixed, !Float.isNaN(p.fixedAt) ? p.fixedAt : c == null || p.fixed.equals("idle") ? 0 : peak(p.fixed, c));
        }
        if (idle != null) o.mix(idle, wrap(beat, idle.length), wrap(beat, p.style.length("idle", idle)), 1, p.style, "idle");
        p.moves.removeIf(m -> {
            Anim.Clip c = a.clips.get(m.clip);
            if (c == null) return true;
            String name = m.clip.endsWith("_b") ? m.clip.substring(0, m.clip.length() - 2) : m.clip;
            PoseSet.Move own = p.style.moves.get(name);
            float t = (now - m.start) / 1e9f, len = p.style.length(name, c), peak = own != null ? own.hold : Math.min(.12f, len * .4f);
            if (m.held && t < 30) t = Math.min(t, peak);
            else if (m.letGo > 0) t = Math.min(peak, (m.letGo - m.start) / 1e9f) + (now - m.letGo) / 1e9f;
            if (t > len) return true;
            o.mix(c, Math.min(t, c.length), t, Math.min(1, (now - m.start) / 3.5e7f) * Math.min(1, (len - t) / .13f), p.style, name);
            return false;
        });
        if (p.end != null) { Anim.Clip c = a.clips.get(p.end); if (c != null) { float t = (now - p.endAt) / 1e9f; o.mix(c, Math.min(t, c.length), Math.min(t, p.style.length(p.end, c)), Math.min(1, t / .2f), p.style, p.end); } }
        return p.pose = o;
    }
    private Performers() {}
}
