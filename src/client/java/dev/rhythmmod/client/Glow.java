package dev.rhythmmod.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** Light: everything drawn between begin and end is added to what's behind it, so it really shines. Also the sparks that fly when a note is hit. */
final class Glow {
    private static BufferBuilder b;
    private static Matrix4f m;

    static void begin(GuiGraphics g) { g.flush(); m = new Matrix4f(g.pose().last().pose()); b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR); }
    static void end() {
        MeshData d = b.build();
        b = null;
        if (d == null) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(d);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
    }

    private static int argb(double a, int rgb) { return (int) (Math.max(0, Math.min(1, a)) * 255) << 24 | rgb & 0xFFFFFF; }
    private static void v(double x, double y, int c) { b.addVertex(m, (float) x, (float) y, 0).setColor(c); }
    static void quad(double ax, double ay, double aa, double bx, double by, double ba, double cx, double cy, double ca, double dx, double dy, double da, int c) { v(ax, ay, argb(aa, c)); v(bx, by, argb(ba, c)); v(cx, cy, argb(ca, c)); v(dx, dy, argb(da, c)); }
    /** a = how bright in the middle; it fades to nothing at the edge */
    static void spot(double x, double y, double r, int c, double a) { spot(x, y, r, r, c, a); }
    static void spot(double x, double y, double rx, double ry, int c, double a) {
        if (a <= .004) return;
        int n = 16, in = argb(a, c), half = argb(a * .32, c), out = argb(0, c);
        for (int i = 0; i < n; i++) {
            double p = i * 2 * Math.PI / n, q = (i + 1) * 2 * Math.PI / n, cp = Math.cos(p), sp = Math.sin(p), cq = Math.cos(q), sq = Math.sin(q);
            v(x, y, in); v(x, y, in); v(x + cq * rx * .45, y + sq * ry * .45, half); v(x + cp * rx * .45, y + sp * ry * .45, half);
            v(x + cp * rx * .45, y + sp * ry * .45, half); v(x + cq * rx * .45, y + sq * ry * .45, half); v(x + cq * rx, y + sq * ry, out); v(x + cp * rx, y + sp * ry, out);
        }
    }
    /** a soft line */
    static void line(double ax, double ay, double bx, double by, double w, int c, double a) { line(ax, ay, bx, by, w, c, a, a); }
    static void line(double ax, double ay, double bx, double by, double w, int c, double a, double a2) {
        double l = Math.max(1e-6, Math.hypot(bx - ax, by - ay)), nx = (ay - by) / l * w / 2, ny = (bx - ax) / l * w / 2;
        quad(ax + nx, ay + ny, 0, bx + nx, by + ny, 0, bx, by, a2, ax, ay, a, c);
        quad(ax, ay, a, bx, by, a2, bx - nx, by - ny, 0, ax - nx, ay - ny, 0, c);
    }
    static void ring(double x, double y, double rx, double ry, double w, int c, double a) {
        if (a <= .004) return;
        int n = 32;
        for (int i = 0; i < n; i++) {
            double p = i * 2 * Math.PI / n, q = (i + 1) * 2 * Math.PI / n, cp = Math.cos(p), sp = Math.sin(p), cq = Math.cos(q), sq = Math.sin(q), h = w / 2;
            quad(x + cp * (rx + h), y + sp * (ry + h), 0, x + cq * (rx + h), y + sq * (ry + h), 0, x + cq * rx, y + sq * ry, a, x + cp * rx, y + sp * ry, a, c);
            quad(x + cp * rx, y + sp * ry, a, x + cq * rx, y + sq * ry, a, x + cq * Math.max(0, rx - h), y + sq * Math.max(0, ry - h), 0, x + cp * Math.max(0, rx - h), y + sp * Math.max(0, ry - h), 0, c);
        }
    }
    /** Lightning. The same seed gives the same bolt. */
    static void bolt(double ax, double ay, double bx, double by, double jump, long seed, double w, int c, double a) {
        Random r = new Random(seed * 7919L + 17);
        double l = Math.hypot(bx - ax, by - ay), nx = (ay - by) / Math.max(1, l), ny = (bx - ax) / Math.max(1, l), px = ax, py = ay;
        int n = Math.max(3, Math.min(26, (int) (l / 13)));
        for (int i = 1; i <= n; i++) {
            double f = i / (double) n, o = i == n ? 0 : (r.nextDouble() - .5) * 2 * jump, x = ax + (bx - ax) * f + nx * o, y = ay + (by - ay) * f + ny * o;
            line(px, py, x, y, w * 3.2, c, a * .55);
            line(px, py, x, y, w, 0xFFFFFF, a);
            if (r.nextInt(5) == 0) line(x, y, x + (r.nextDouble() - .5) * jump * 5, y + (r.nextDouble() - .5) * jump * 5, w * 1.4, c, a * .8, 0);
            px = x; py = y;
        }
    }

    // ---------------------------------------------------------------- sparks

    private static final Random R = new Random();
    /** x, y, speed x, speed y, born (ns), seconds it lives, colour, size, kind: 0 = spark, 1 = ring, 2 = flash */
    static void burst(List<double[]> l, double x, double y, int c, double size, boolean boost) {
        double now = System.nanoTime();
        int n = Config.now.splash ? boost ? 22 : 12 : 4;
        for (int i = 0; i < n; i++) {
            double a = R.nextDouble() * Math.PI * 2, v = size * (2.2 + R.nextDouble() * (boost ? 7 : 4.5));
            l.add(new double[]{x, y, Math.cos(a) * v, Math.sin(a) * v - size * 2.2, now, .3 + R.nextDouble() * (boost ? .5 : .28), i % 3 == 0 ? 0xFFFFFF : boost && i % 3 == 1 ? 0xFFC43A : c, size * (.09 + R.nextDouble() * .09), 0});
        }
        l.add(new double[]{x, y, size * (boost ? 1.5 : 1.05), 0, now, .28, boost ? 0xFFC43A : c, size * .2, 1});
        l.add(new double[]{x, y, 0, 0, now, .2, c, size * (boost ? 1.9 : 1.4), 2});
        while (l.size() > 420) l.remove(0);
    }
    static void sparks(GuiGraphics g, List<double[]> l) {
        if (l.isEmpty()) return;
        double now = System.nanoTime();
        l.removeIf(s -> now - s[4] > s[5] * 1e9);
        begin(g);
        for (double[] s : l) {
            double a = (now - s[4]) / 1e9, f = 1 - a / s[5];
            int c = (int) s[6];
            if (s[8] == 1) { double r = s[7] + s[2] * (1 - f * f); ring(s[0], s[1], r, r, s[7] * 2 * f + 1, c, f * .8); }
            else if (s[8] == 2) { spot(s[0], s[1], s[7], c, f * .75); spot(s[0], s[1], s[7] * .4, 0xFFFFFF, f * .7); }
            else {
                double drag = (1 - Math.exp(-a * 3)) / 3, x = s[0] + s[2] * drag, y = s[1] + s[3] * drag + a * a * s[7] * 260, vx = s[2] * Math.exp(-a * 3), vy = s[3] * Math.exp(-a * 3) + a * s[7] * 520, k = .035;
                line(x - vx * k, y - vy * k, x, y, s[7] * 2.4, c, 0, f);
                spot(x, y, s[7] * 2, c, f * .8);
            }
        }
        end();
    }
    private Glow() {}
}
