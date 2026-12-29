package dev.rhythmmod.client;

import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;

/** How Overdrive looks: lightning along the notes, light at the edges of the screen, a name that slams in, and the meter. */
final class Overdrive {
    static final int GOLD = 0xFFB52A, HOT = 0xFF6A1E, VIOLET = 0x8A5BFF;

    private static boolean calm() { return Config.now.effects < 2; }

    /** Around the edges of somebody's notes. */
    static void edge(GuiGraphics g, double[][] lines, double beat) {
        long k = calm() ? 1 : System.nanoTime() / 55_000_000L;
        double p = Math.exp(-(beat - Math.floor(beat)) * 4);
        Glow.begin(g);
        int i = 0;
        for (double[] l : lines) {
            Glow.line(l[0], l[1], l[2], l[3], 22 + 10 * p, GOLD, .5 + .25 * p, .12);
            Glow.line(l[0], l[1], l[2], l[3], 7, 0xFFE9A8, .9, .35);
            Glow.bolt(l[0], l[1], l[2], l[3], 5, k + i * 31, 1.5, HOT, .85);
            Glow.bolt(l[0], l[1], l[2], l[3], 8, k / 2 + i * 57, 1, VIOLET, .5);
            i++;
        }
        Glow.end();
    }

    /** Over the whole screen, under the notes. since = seconds it has been running, left = how much of it is left (1 to 0) */
    static void screen(GuiGraphics g, int w, int h, double beat, double since, double left) {
        double p = Math.exp(-(beat - Math.floor(beat)) * 4), a = Math.min(1, since * 4) * Math.min(1, left * 8), e = 34 + 26 * p;
        Glow.begin(g);
        // soft light from the edges: half as deep and again on top, so it falls off gently
        for (int i = 0; i < 2; i++) {
            double d = i == 0 ? e : e * 2.4, k = (i == 0 ? .3 : .16) * a * (.75 + .25 * p);
            Glow.quad(0, h, k * 1.2, w, h, k * 1.2, w, h - d, 0, 0, h - d, 0, HOT);
            Glow.quad(0, 0, k, d, 0, 0, d, h, 0, 0, h, k, GOLD);
            Glow.quad(w, 0, k, w - d, 0, 0, w - d, h, 0, w, h, k, GOLD);
            Glow.quad(0, 0, k * .6, w, 0, k * .6, w, d * .7, 0, 0, d * .7, 0, GOLD);
        }
        if (!calm()) { // rushing past
            double t = System.nanoTime() / 1e9;
            Random r = new Random(5);
            for (int i = 0; i < 34; i++) {
                double an = r.nextDouble() * Math.PI * 2, sp = .8 + r.nextDouble() * 1.2, f = (t * sp + r.nextDouble()) % 1, far = Math.hypot(w, h) * .55, d0 = far * (.55 + f * .6), d1 = d0 + far * (.1 + .2 * f);
                double cx = w / 2.0, cy = h / 2.0, dx = Math.cos(an), dy = Math.sin(an);
                Glow.line(cx + dx * d0, cy + dy * d0, cx + dx * d1, cy + dy * d1, 2 + 3 * f, i % 3 == 0 ? VIOLET : i % 3 == 1 ? 0xFFFFFF : GOLD, 0, .5 * a * f);
            }
            for (int i = 0; i < 26; i++) { double x = r.nextDouble() * w, f = (t * (.12 + r.nextDouble() * .2) + r.nextDouble()) % 1, y = h * (1.02 - f * .7); Glow.spot(x + Math.sin(t * 2 + i) * 9, y, 2 + r.nextDouble() * 3, i % 2 == 0 ? GOLD : HOT, .8 * a * (1 - f)); } // embers
        }
        if (since < .5 && !calm()) { double f = since / .5; Glow.ring(w / 2.0, h * .5, w * .75 * f, w * .75 * f, 90 * (1 - f) + 6, GOLD, .7 * (1 - f)); }
        Glow.end();
    }

    /** The name, for a moment. */
    static void name(GuiGraphics g, int w, int h, double since) {
        if (since > 1.25) return;
        double in = Math.min(1, since / .16), out = Math.max(0, (since - .95) / .3), y = h * .3, half = 21 * (1 - out), slide = (1 - in) * w;
        int a = (int) (235 * (1 - out));
        if (a < 10) return;
        for (int i = 0; i < 2; i++) { // two bands from either side
            double s = i == 0 ? -slide : slide, top = i == 0 ? y - half : y, bot = i == 0 ? y : y + half;
            Glow.begin(g);
            Glow.quad(s, top, .0, w / 2.0 + s, top, .75 * (1 - out), w / 2.0 + s, bot, .75 * (1 - out), s, bot, 0, i == 0 ? GOLD : HOT);
            Glow.quad(w / 2.0 + s, top, .75 * (1 - out), w + s, top, 0, w + s, bot, 0, w / 2.0 + s, bot, .75 * (1 - out), i == 0 ? GOLD : HOT);
            Glow.end();
        }
        double pop = 1 + 1.6 * (1 - in) + .25 * Math.max(0, 1 - Math.abs(since - .2) * 8), sx = calm() || since > .4 ? 0 : (Math.random() - .5) * 5;
        big(g, "OVERDRIVE", w / 2.0 + sx, y - 1, 4 * pop, a << 24 | 0xFFF3C8, 0x5A2200);
        big(g, "everything counts double", w / 2.0, y + half + 9, 1, a << 24 | 0xFFFFFF, 0x3A1A00);
    }

    /** Text with a thick edge, for things that have to stand out. */
    static void big(GuiGraphics g, String s, double x, double y, double size, int c, int edge) {
        var f = net.minecraft.client.Minecraft.getInstance().font;
        int a = c >>> 24;
        if (a < 10) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale((float) size, (float) size, 1);
        int l = -f.width(s) / 2, e = (a * 9 / 10) << 24 | edge & 0xFFFFFF;
        if ((e >>> 24) > 9) for (int i = 0; i < 9; i++) if (i != 4) { g.pose().pushPose(); g.pose().translate((i % 3 - 1) * .8f, (i / 3 - 1) * .8f, 0); g.drawString(f, s, l, -4, e, false); g.pose().popPose(); }
        g.flush();
        g.drawString(f, s, l, -4, c, false);
        g.pose().popPose();
    }

    /** The meter: twelve lamps round a bolt. It needs six of them. */
    static void meter(GuiGraphics g, double x, double y, dev.rhythmmod.song.Run run, double t, double beat) {
        boolean on = run.boosting(t), ready = run.energy >= .5;
        double full = on ? run.boostLeft(t) : run.energy, r = 15, p = Math.exp(-(beat - Math.floor(beat)) * 4), spin = on && !calm() ? System.nanoTime() / 1e9 : 0;
        Styles.pen(g).oval(x, y, r + 4, r + 4, 0xE6100C1E, 0xE61C1433);
        Styles.pen(g).circle(x, y, r + 4, 1.2, on || ready ? 0xFFFFC043 : 0xFF4A4378);
        for (int i = 0; i < 12; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 6 + spin + .05, k = Math.max(0, Math.min(1, full * 12 - i));
            int c = on ? 0xFFC43A : ready ? 0xFFC43A : i < 6 ? 0x7C6BFF : 0xC08AFF;
            Styles.pen(g).arc(x, y, r, r, 4.2, a, a + Math.PI / 6 - .1, 0xFF2A2446);
            if (k > 0) Styles.pen(g).arc(x, y, r, r, 4.2, a, a + (Math.PI / 6 - .1) * k, 0xFF000000 | c);
        }
        if (on || ready) { Glow.begin(g); Glow.ring(x, y, r + 1, r + 1, 13 + 7 * p, GOLD, .55 + .35 * p); Glow.spot(x, y, r * (1.1 + .3 * p), GOLD, .5); Glow.end(); }
        int c = on || ready ? 0xFFFFF0C0 : 0xFF8F85C8;
        double s = on || ready ? 1 + .12 * p : 1;
        Styles.pen(g).tri(x + 2.5 * s, y - 8.5 * s, x - 5.5 * s, y + 1.4 * s, x + .6 * s, y + 1.4 * s, c);
        Styles.pen(g).tri(x - 2.5 * s, y + 8.5 * s, x + 5.5 * s, y - 1.4 * s, x - .6 * s, y - 1.4 * s, c);
        g.flush();
        String w = on ? "x2" : ready ? Pad.boostName() : "";
        if (!w.isEmpty()) big(g, w, x, y + r + 11, on ? 1.3 : .95, 0xFFFFE9A8, 0x3A1A00);
    }
    private Overdrive() {}
}
