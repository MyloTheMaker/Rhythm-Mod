package dev.rhythmmod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Run;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** One player's notes coming down (or up) the screen. */
final class Highway {
    static final int PINK = 0xFF4FA3, CYAN = 0x35D6FF, LIME = 0x74E84A, RED = 0xFF5A4F, GOLD = 0xFFD34A;
    private static final int[] BY_DIR = {PINK, CYAN, LIME, RED, GOLD};
    static final String[] SKINS = {"arrow", "gem", "heart", "bar"};

    private static final ResourceLocation STAR = RhythmMod.id("textures/gui/star.png");
    static boolean middle(int lane, int lanes) { return (lanes == 5 || lanes == 7 || lanes == 9) && lane == lanes / 2; }
    static int color(int lane, int lanes) { return middle(lane, lanes) ? GOLD : BY_DIR[Performers.dir(lane, lanes)]; }

    private final Session.Player p;
    private final double cx, near, far, w;
    private final boolean tilt;

    /** cx = middle on screen, w = width of a lane */
    Highway(Session.Player p, double cx, double w, int height) {
        this.p = p;
        this.cx = cx;
        this.w = w;
        tilt = Config.now.tilt;
        boolean down = Config.now.down;
        near = down ? height - w * .95 - 8 : w * .75 + 10;
        far = down ? -w : height + w;
    }

    private double scale(double d) { return tilt ? 1 / (1 + Math.max(-.12, d) * 1.7) : 1; }
    /** d = 0 at the line, 1 at the far end */
    private double y(double d) { return near + (far - near) * (tilt ? (1 - scale(d)) / (1 - scale(1)) * .72 : d); }
    private double x(double lane, double d) { return cx + (lane - (p.part.lanes - 1) / 2.0) * w * scale(d); }

    void draw(GuiGraphics g, double time, boolean mine) {
        int lanes = p.part.lanes;
        PoseStack pose = g.pose();
        double show = 1500 / (Session.chart.speed * Config.now.speed) * Session.rate; // ms from the far end to the line
        long now = System.nanoTime();

        // the lane behind the notes
        int dark = (int) (Config.now.cover * 255 * (mine ? 1 : .8)) << 24 | 0x0B0A14;
        for (int i = 0; i < (tilt ? 24 : 1); i++) {
            double a = tilt ? i / 24.0 : 0, b = tilt ? (i + 1) / 24.0 : 1, y0 = Math.min(y(a), y(b)), y1 = Math.max(y(a), y(b));
            if (i == 0) { if (Config.now.down) y1 = g.guiHeight(); else y0 = 0; }
            int l = (int) x(-.5, (a + b) / 2) - 3, r = (int) x(lanes - .5, (a + b) / 2) + 3;
            g.fill(l, (int) y0, r, (int) Math.ceil(y1), dark);
        }
        double beatMs = 60000 / Session.song.bpmAt(time);
        double b0 = Math.ceil(Session.song.beatAt(time) / 4) * 4;
        for (int i = 0; i < 12; i++) {
            double d = ((b0 + i * 4) - Session.song.beatAt(time)) * beatMs / show;
            if (d > 1) break;
            g.fill((int) x(-.5, d), (int) y(d), (int) x(lanes - .5, d), (int) y(d) + 1, 0x30FFFFFF);
        }

        ResourceLocation tex = RhythmMod.id("textures/gui/" + Config.now.skin + ".png");
        RenderSystem.enableBlend();
        double pulse = Session.on ? Math.exp(-(Session.beat() - Math.floor(Session.beat())) * 6) : 0;
        for (int l = 0; l < lanes; l++) {
            boolean pressed = p.me ? p.down[l] != 0 : p.run.held(l);
            sprite(g, pose, tex, 1, l, 0, .96 + pulse * .05 - (pressed ? .1 : 0), pressed ? tint(color(l, lanes), .75f) : 0xFFFFFF, 1);
        }

        List<Note> notes = p.run.notes;
        // holds first, so notes lie on top
        for (int pass = 0; pass < 2; pass++) for (int i = Math.max(0, start(notes, time - 12000)); i < notes.size(); i++) {
            Note n = notes.get(i);
            double d = (n.time() - time) / show;
            if (d > 1.1) break;
            boolean missed = p.run.missed(i), waiting = p.run.waiting(i), holding = p.run.holds(i);
            if (pass == 0) {
                if (n.length() <= 0 || !waiting && !holding && !missed) continue;
                double e = Math.min(1.05, (n.end() - time) / show), s = holding ? 0 : Math.max(-.2, d);
                if (e <= s) continue;
                int c = color(n.lane(), lanes), rgb = missed ? tint(c, .35f) : c;
                int steps = tilt ? 14 : 1;
                for (int k = 0; k < steps; k++) {
                    double a = s + (e - s) * k / steps, b = s + (e - s) * (k + 1) / steps, half = w * .17 * scale((a + b) / 2), y0 = Math.min(y(a), y(b)), y1 = Math.max(y(a), y(b)), mx = x(n.lane(), (a + b) / 2);
                    g.fill((int) Math.round(mx - half), (int) Math.round(y0), (int) Math.round(mx + half), (int) Math.round(y1), (missed ? 0x70 : 0xD8) << 24 | rgb);
                    g.fill((int) Math.round(mx - half * .3), (int) Math.round(y0), (int) Math.round(mx + half * .3), (int) Math.round(y1), (missed ? 0x20 : holding ? 0xB0 : 0x60) << 24 | 0xFFFFFF);
                }
            } else if ((waiting || missed) && d > -.35) sprite(g, pose, tex, 0, n.lane(), d, 1, missed ? tint(color(n.lane(), lanes), .4f) : color(n.lane(), lanes), missed ? .5f : 1);
        }

        for (int l = 0; l < lanes; l++) {
            double age = (now - p.lit[l]) / 1e9;
            boolean held = p.run.held(l);
            if (p.lit[l] != 0 && (age < .24 || held)) {
                double k = held ? .5 + .2 * Math.sin(now / 4e7) : 1 - age / .24;
                sprite(g, pose, tex, 2, l, 0, 1.02 + (held ? .06 : .32 * (1 - k)), color(l, lanes), (float) k * (Config.now.splash ? 1 : .6f));
            }
        }
        g.setColor(1, 1, 1, 1);
        if (mine && Tutorial.on()) for (int l = 0; l < lanes; l++) text(g, Tutorial.key(l), x(l, 0), near + (Config.now.down ? w * .52 : -w * .52), 1, 0xFFFFFFFF);

        // what the last hit was worth
        if (p.said != null && now - p.saidAt < 550_000_000L) {
            double age = (now - p.saidAt) / 1e9, pop = 1 + .35 * Math.max(0, 1 - age * 9);
            String s = switch (p.said) { case SICK -> "SICK!"; case GOOD -> "GOOD"; case OK -> "OK"; case BAD -> "BAD"; default -> "MISS"; };
            int c = switch (p.said) { case SICK -> CYAN; case GOOD -> LIME; case OK -> GOLD; case BAD -> 0xFF9A4A; default -> RED; };
            int alpha = (int) (255 * Math.min(1, (.55 - age) / .2));
            text(g, s, cx, g.guiHeight() * .5 - 10, (mine ? 2.1 : 1.4) * pop, Math.max(8, alpha) << 24 | c);
        }
        if (p.combo >= 5) text(g, String.valueOf(p.combo), cx, g.guiHeight() * .5 + (mine ? 9 : 5), mine ? 1.6 : 1.1, 0xFFFFFFFF);
    }

    private static int start(List<Note> n, double t) { int a = 0, b = n.size(); while (a < b) { int m = (a + b) >>> 1; if (n.get(m).time() < t) a = m + 1; else b = m; } return a; }
    static int tint(int c, float k) { return (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k); }

    private void sprite(GuiGraphics g, PoseStack pose, ResourceLocation tex, int cell, int lane, double d, double size, int rgb, float alpha) {
        boolean star = middle(lane, p.part.lanes) && !Config.now.skin.equals("bar") && !Config.now.skin.equals("gem");
        if (star) { tex = STAR; size *= 1.1; }
        double s = w * .98 * size * scale(d);
        pose.pushPose();
        pose.translate(x(lane, d), y(d), 0);
        if (star) { if (cell == 0) pose.mulPose(Axis.ZP.rotationDegrees((float) Math.sin(System.nanoTime() / 1.6e8 + d * 6) * 12)); } // it rocks on its way
        else if (Config.now.skin.equals("arrow")) {
            pose.mulPose(Axis.ZP.rotationDegrees(new int[]{0, -90, 90, 180, 0}[Performers.dir(lane, p.part.lanes)]));
        }
        pose.scale((float) (s / 64), (float) (s / 64), 1);
        g.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, alpha);
        RenderSystem.enableBlend();
        g.blit(tex, -32, -32, 64, 64, cell * 64, 0, 64, 64, 192, 64);
        g.setColor(1, 1, 1, 1);
        pose.popPose();
    }

    static void text(GuiGraphics g, String s, double x, double y, double scale, int color) {
        Font f = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale((float) scale, (float) scale, 1);
        g.drawString(f, s, -f.width(s) / 2, -4, color, true);
        g.pose().popPose();
    }
}
