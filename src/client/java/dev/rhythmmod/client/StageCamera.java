package dev.rhythmmod.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Films the show. Steps back for bigger bands, cuts on the bar, and in a battle leans towards whoever's turn it is. */
public final class StageCamera {
    private static Vec3 smooth;
    private static long last;
    private static int shot = -1;

    static boolean active() { return Config.now.camera && Session.song != null && (Session.on || Session.loading || Session.over) && !Session.watching && (Minecraft.getInstance().screen instanceof PlayScreen || Minecraft.getInstance().screen instanceof ResultsScreen) && !Vr.on(); }

    /** x, y, z, yaw, pitch; null = leave the view alone */
    public static double[] place(float partial) {
        if (!active()) { smooth = null; shot = -1; return null; }
        List<Vec3> all = new ArrayList<>(), star = new ArrayList<>();
        double beat = Session.beat();
        int turn = Session.song.focusAt(Session.time());
        String singer = turn == 0 ? "player" : turn == 1 ? "opponent" : "";
        Session.Player best = null;
        for (Session.Player p : Session.players.values()) {
            Vec3 v = Session.whereIs(p, partial);
            if (v == null || v.distanceToSqr(Session.center) > 40 * 40) continue;
            all.add(v);
            if (best == null || p.combo > best.combo) best = p;
        }
        if (all.isEmpty()) return null;
        boolean named = Session.players.values().stream().anyMatch(p -> p.part.id.equals(singer));
        boolean duel = Session.players.values().stream().anyMatch(p -> p.side == 1);
        for (Session.Player p : Session.players.values()) {
            boolean on = duel ? turn >= 0 && (named ? p.part.id.equals(singer) : p.side == turn) : p == best;
            Vec3 v = on ? Session.whereIs(p, partial) : null;
            if (v != null && v.distanceToSqr(Session.center) <= 40 * 40) star.add(v);
        }
        double a = Math.toRadians(Session.yaw);
        Vec3 front = new Vec3(-Math.sin(a), 0, Math.cos(a)), side = new Vec3(Math.cos(a), 0, Math.sin(a)); // side = to the right on screen
        Vec3 mid = mean(all), who = star.isEmpty() ? mid : mean(star);
        double wide = 0;
        for (Vec3 v : all) wide = Math.max(wide, Math.max(Math.abs(v.subtract(mid).dot(side)), Math.abs(v.subtract(mid).dot(front))));

        int bars = duel ? 8 : 16, n = (int) Math.floor(Math.max(0, beat) / bars);
        double t = Math.max(0, beat) / bars - n, wave = Math.sin(beat * Math.PI / 16);
        if (Session.over) { n = 0; t = Math.min(1, t); }
        double dist = 3.1 + wide * 1.55, angle = 0, up = 1.35, look = 1.05, aside = 0;
        Vec3 at;
        if (duel) {
            // both in view, leaning to the one who's playing; now and then a closer look
            boolean close = !star.isEmpty() && n % 4 == 3 && !Session.over;
            at = mid.lerp(who, close ? .8 : .22);
            dist = close ? 3 : 2.3 + wide * 1.6;
            angle = (who.subtract(mid).dot(side) > 0 ? -1 : 1) * (star.isEmpty() ? 0 : close ? 24 : 9) + wave * 3;
            up = close ? 1.15 : 1.5;
        } else {
            aside = Config.now.center ? 0 : .27; // keep them clear of the notes
            int kind = Session.over ? 2 : n % 6;
            boolean band = all.size() > 1;
            at = band && (kind == 1 || kind == 4) ? who : mid;
            switch (kind) {
                case 0 -> angle = -14 + 28 * t;
                case 1 -> { dist = 2.5; angle = 38 - 14 * t; up = 1.3; look = 1.15; }
                case 2 -> { up = .45; look = 1.25; angle = -20 + 8 * wave; dist *= .95; }
                case 3 -> { up = 3.4 - 2 * t; dist *= 1.25; look = .9; angle = 10 * wave; }
                case 4 -> { dist = 2.35; angle = -42 + 16 * t; up = 1.55; look = 1.1; }
                default -> { angle = 60 - 120 * t; dist *= 1.1; up = 1.2 + .4 * wave; }
            }
        }
        // Live Band: the band stands above the boards
        boolean live = !Session.over && Styles.now() == Styles.Style.LIVE && (Session.solo || !duel);
        if (live) { aside = 0; at = mid; angle = Math.max(-26, Math.min(26, angle)); up = 1.9; look = 1.1; dist = Math.max(4.3, 3.6 + wide * 1.5); }
        if (Config.now.bump && Session.on && beat > 0) { double k = Math.exp(-(beat - Math.floor(beat)) * 5) * ((int) Math.floor(beat) % 4 == 0 ? .05 : .022); dist *= 1 - k; }

        // cuts jump, everything else glides
        long now = System.nanoTime();
        double dt = Math.min(.1, (now - last) / 1e9);
        last = now;
        int cut = duel ? n / 4 * 2 + (n % 4 == 3 ? 1 : 0) : n;
        if (smooth == null || cut != shot && !duel) smooth = at; else smooth = smooth.lerp(at, 1 - Math.exp(-dt * 5));
        shot = cut;

        double r = Math.toRadians(angle);
        Vec3 out = front.scale(Math.cos(r)).add(side.scale(Math.sin(r))), right = new Vec3(out.z, 0, -out.x);
        Vec3 target = smooth.add(0, look, 0).add(right.scale(dist * aside)), pos = target.add(out.scale(dist)).add(0, up - look, 0);
        // never inside a wall
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.player;
        if (mc.level != null && e != null) {
            HitResult h = mc.level.clip(new ClipContext(target, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
            if (h.getType() != HitResult.Type.MISS) { Vec3 back = target.subtract(pos).normalize(); pos = h.getLocation().add(back.scale(.25)); }
        }
        Vec3 d = target.subtract(pos);
        return new double[]{pos.x, pos.y, pos.z, Math.toDegrees(Math.atan2(-d.x, d.z)), -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))) + (live ? 15 : 0)};
    }

    private static Vec3 mean(List<Vec3> l) { Vec3 s = Vec3.ZERO; for (Vec3 v : l) s = s.add(v); return s.scale(1.0 / l.size()); }

    /** In a headset the view is yours: a camera that moves by itself makes people sick. */
    static final class Vr {
        private static final boolean THERE = FabricLoader.getInstance().isModLoaded("vivecraft");
        private static java.lang.reflect.Field running;
        private static boolean looked;
        static boolean on() {
            if (!THERE) return false;
            if (!looked) {
                looked = true;
                for (String f : new String[]{"VR_RUNNING", "vrRunning"}) try { running = Class.forName("org.vivecraft.client_vr.VRState").getField(f); break; } catch (ReflectiveOperationException | LinkageError ignored) {}
            }
            try { return running != null && running.getBoolean(null); } catch (ReflectiveOperationException e) { return false; }
        }
    }
    private StageCamera() {}
}
