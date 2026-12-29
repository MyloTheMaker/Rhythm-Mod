package dev.rhythmmod.client;

import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Song;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** What a song's own events make the screen look like at one moment. Worked out from scratch each time, so jumping about in a song just works. */
final class Show {
    double speed = 1, zoom = 1, tilt, spin, shake, wobble, flip, swap, lights, veil, dawn, hud = 1, fade, flash, textAge = 99, textFor, sectionAge = 99;
    int fadeColor, flashColor = 0xFFFFFF;
    String text = "", section = "", style = "";
    boolean kiai;
    final Map<String, Double> overlays = new LinkedHashMap<>(), pictures = new LinkedHashMap<>();

    /** Something on its way from one value to another. */
    private static final class Ramp {
        double from, to, start, len;
        Ramp(double v) { from = to = v; }
        double at(double t) { if (len <= 0 || t >= start + len) return to; double f = Math.max(0, (t - start) / len); return from + (to - from) * f * f * (3 - 2 * f); }
        void go(double t, double v, double sec) { from = at(t); to = v; start = t; len = sec * 1000; }
    }

    static Show at(Song s, double t) {
        Show o = new Show();
        int fx = Config.now.effects;
        Ramp speed = new Ramp(1), zoom = new Ramp(1), tilt = new Ramp(0), hud = new Ramp(1), fade = new Ramp(0), flip = new Ramp(0), swap = new Ramp(0), wobble = new Ramp(0), lights = new Ramp(0), veil = new Ramp(0), dawn = new Ramp(0);
        Map<String, double[]> over = new LinkedHashMap<>(), pics = new LinkedHashMap<>();
        double lastFlash = -1e9;
        for (Cue c : s.cues) {
            if (c.time() > t) break;
            double age = (t - c.time()) / 1000, a = c.a(), b = c.b();
            switch (c.type()) {
                case "section" -> { o.section = c.text(); o.sectionAge = age; }
                case "kiai" -> o.kiai = a > 0;
                case "text" -> { o.text = c.text(); o.textAge = age; o.textFor = a; }
                case "style" -> { if (fx > 0) o.style = c.text(); }
                default -> { if (fx == 0) continue; }
            }
            switch (c.type()) {
                // never more than about three a second, whatever the mod asks for
                case "flash" -> { if (c.time() - lastFlash < 340) continue; lastFlash = c.time(); if (age < a) { o.flash = 1 - age / a; o.flashColor = color(c.text(), 0xFFFFFF); } else o.flash = 0; }
                case "fade" -> { if (b > 0) o.fadeColor = color(c.text(), 0); fade.go(c.time(), b, a); }
                case "shake" -> { if (age < a) o.shake = Math.max(o.shake, b * (1 - .4 * age / a)); }
                case "zoom" -> o.zoom += a * Math.exp(-age * 6);
                case "zoomto" -> zoom.go(c.time(), a, b);
                case "speed" -> speed.go(c.time(), a, b);
                case "hud" -> hud.go(c.time(), a, b);
                case "tilt" -> tilt.go(c.time(), a, b);
                case "flip" -> flip.go(c.time(), a, .35);
                case "swap" -> swap.go(c.time(), a, .5);
                case "wobble" -> wobble.go(c.time(), a, .6);
                case "lights" -> lights.go(c.time(), a, b);
                case "veil" -> veil.go(c.time(), a, b);
                case "dawn" -> dawn.go(c.time(), a, b);
                case "spin" -> { if (age < b) { double f = age / b; o.spin += 360 * a * f * f * (3 - 2 * f); } }
                case "overlay" -> { if (b <= 0) { double[] w = over.get(c.text()); if (w != null) w[3] = c.time(); } else over.put(c.text(), new double[]{c.time(), a, b, 1e12}); }
                case "picture" -> { if (b <= 0) pics.remove(c.text()); else pics.put(c.text(), new double[]{c.time(), a, b, 1e12}); }
                default -> { }
            }
        }
        o.zoom = Math.max(.6, Math.min(1.35, 1 + (o.zoom - 1) * .7 + (zoom.at(t) - 1) * .45));
        o.speed = Math.max(.1, speed.at(t));
        o.tilt = tilt.at(t); o.hud = Math.max(0, Math.min(1, hud.at(t))); o.fade = fade.at(t); o.flip = flip.at(t); o.swap = swap.at(t); o.wobble = wobble.at(t); o.lights = lights.at(t); o.veil = veil.at(t); o.dawn = dawn.at(t);
        o.tilt = Math.max(-40, Math.min(40, o.tilt));
        over.forEach((k, w) -> o.overlays.put(k, seen(w, t)));
        pics.forEach((k, w) -> o.pictures.put(k, seen(w, t)));
        o.overlays.values().removeIf(v -> v <= .01);
        o.pictures.values().removeIf(v -> v <= .01);
        if (fx == 1) { o.flash = o.shake = o.spin = o.wobble = 0; o.tilt *= .4; o.zoom = 1 + (o.zoom - 1) * .3; o.overlays.remove("static"); o.overlays.remove("glitch"); o.overlays.replaceAll((k, v) -> v * .6); }
        return o;
    }
    private static double seen(double[] w, double t) { double age = (t - w[0]) / 1000, end = Math.min(w[1] > 0 ? w[1] : 1e9, (w[3] - w[0]) / 1000 + .4); return w[2] * Math.min(1, age / .25) * Math.max(0, Math.min(1, (end - age) / .4)); }
    static int color(String s, int d) { try { return s.isBlank() ? d : (int) Long.parseLong(s, 16) & 0xFFFFFF; } catch (NumberFormatException e) { return d; } }

    /** Moves the whole board the way the song wants it, runs r, and puts it back. */
    void board(GuiGraphics g, double cx, double cy, Runnable r) {
        long n = System.nanoTime() / 16_000_000L;
        Random q = new Random(n);
        double sx = shake * 9 * (q.nextDouble() - .5) * 2, sy = shake * 9 * (q.nextDouble() - .5) * 2, w = wobble * 4 * Math.sin(System.nanoTime() / 5e8);
        g.pose().pushPose();
        g.pose().translate(cx + sx, cy + sy, 0);
        if (tilt + spin + w != 0) g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees((float) (tilt + spin + w)));
        g.pose().scale((float) zoom, (float) zoom, 1);
        g.pose().translate(-cx, -cy, 0);
        r.run();
        g.pose().popPose();
    }

    private static int argb(double a, int c) { return (int) (Math.max(0, Math.min(1, a)) * 255) << 24 | c & 0xFFFFFF; }

    /** Behind the notes, so they can always be read. */
    void back(GuiGraphics g, int w, int h, Map<String, ResourceLocation> files, Map<String, int[]> sizes, double beat) {
        if (fade > .01) g.fill(0, 0, w, h, argb(fade * .92, fadeColor));
        if (dawn > .01) { // the sun comes up
            var p = Styles.pen(g);
            p.quad(0, 0, argb(dawn * .5, 0x3A4FA8), w, 0, argb(dawn * .5, 0x3A4FA8), w, h * .55, argb(dawn * .6, 0xE86A7A), 0, h * .55, argb(dawn * .6, 0xE86A7A));
            p.quad(0, h * .55, argb(dawn * .6, 0xE86A7A), w, h * .55, argb(dawn * .6, 0xE86A7A), w, h, argb(dawn * .75, 0xFFC25A), 0, h, argb(dawn * .75, 0xFFC25A));
            double x = w * .5, y = h * (1.12 - .62 * dawn), r = h * .13;
            Glow.begin(g);
            Glow.spot(x, y, r * 5, 0xFFB45A, .7 * dawn);
            for (int i = 0; i < 12; i++) { double q = i * Math.PI / 6 + System.nanoTime() / 1.4e10, s = r * 7; Glow.quad(x, y, .22 * dawn, x, y, .22 * dawn, x + Math.cos(q + .11) * s, y + Math.sin(q + .11) * s, 0, x + Math.cos(q - .11) * s, y + Math.sin(q - .11) * s, 0, 0xFFD890); }
            Glow.end();
            p.oval(x, y, r, r, argb(Math.min(1, dawn * 1.4), 0xFFF1C4));
            g.flush();
        }
        if (kiai) { double p = Math.exp(-(beat - Math.floor(beat)) * 4); Glow.begin(g); Glow.quad(0, h, .28 + .22 * p, w, h, .28 + .22 * p, w, h * .55, 0, 0, h * .55, 0, (int) Math.floor(beat) % 2 == 0 ? Highway.PINK : Highway.CYAN); Glow.end(); }
        pictures.forEach((k, a) -> {
            ResourceLocation r = files.get(k);
            int[] s = sizes.get(k);
            if (r == null || s == null) return;
            double f = Math.min(w / (double) s[0], h / (double) s[1]);
            int pw = (int) (s[0] * f), ph = (int) (s[1] * f);
            g.flush();
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.setColor(1, 1, 1, (float) Math.min(.85, a));
            g.blit(r, (w - pw) / 2, (h - ph) / 2, pw, ph, 0, 0, s[0], s[1], s[0], s[1]);
            g.setColor(1, 1, 1, 1);
        });
        overlays.forEach((k, a) -> overlay(g, k, a, w, h, beat));
    }

    private static void edges(GuiGraphics g, int w, int h, int c, double a, double deep) {
        var p = Styles.pen(g);
        int in = argb(0, c), out = argb(a, c);
        double d = h * deep, e = w * deep;
        p.quad(0, 0, out, w, 0, out, w, d, in, 0, d, in);
        p.quad(0, h, out, w, h, out, w, h - d, in, 0, h - d, in);
        p.quad(0, 0, out, e, 0, in, e, h, in, 0, h, out);
        p.quad(w, 0, out, w - e, 0, in, w - e, h, in, w, h, out);
    }
    /** Dark, except for a round patch of light. */
    static void light(GuiGraphics g, double x, double y, double r, double a, int w, int h) {
        var p = Styles.pen(g);
        double far = Math.hypot(w, h) * 1.1;
        for (int i = 0; i < 40; i++) {
            double q = i * Math.PI / 20, u = (i + 1) * Math.PI / 20, cq = Math.cos(q), sq = Math.sin(q), cu = Math.cos(u), su = Math.sin(u);
            p.quad(x + cq * r * .7, y + sq * r * .7, 0, x + cu * r * .7, y + su * r * .7, 0, x + cu * r, y + su * r, argb(a, 0), x + cq * r, y + sq * r, argb(a, 0));
            p.quad(x + cq * r, y + sq * r, argb(a, 0), x + cu * r, y + su * r, argb(a, 0), x + cu * far, y + su * far, argb(a, 0), x + cq * far, y + sq * far, argb(a, 0));
        }
    }

    static void overlay(GuiGraphics g, String kind, double a, int w, int h, double beat) {
        double t = System.nanoTime() / 1e9 % 10000, p = Math.exp(-(beat - Math.floor(beat)) * 4);
        Random r = new Random(kind.equals("static") || kind.equals("glitch") ? (long) (t * 14) : 11);
        switch (kind) {
            case "vignette" -> edges(g, w, h, 0, a, .34);
            case "blood" -> { edges(g, w, h, 0x8A0010, a, .3 + .05 * p); for (int i = 0; i < 26; i++) { double x = r.nextDouble() * w, l = h * (.06 + r.nextDouble() * .22) * (1 + .1 * Math.sin(t + i)), k = 2 + r.nextDouble() * 5; Styles.pen(g).quad(x, 0, argb(a, 0x9A0014), x + k, 0, argb(a, 0x9A0014), x + k * .7, l, argb(a * .7, 0x6A000C), x + k * .3, l, argb(a * .7, 0x6A000C)); } }
            case "bars" -> { int b = (int) (h * .11 * Math.min(1, a)); g.fill(0, 0, w, b, 0xFF000000); g.fill(0, h - b, w, h, 0xFF000000); }
            case "static" -> { for (int i = 0; i < 420; i++) { int x = r.nextInt(w), y = r.nextInt(h), v = 60 + r.nextInt(190); g.fill(x, y, x + 1 + r.nextInt(5), y + 1 + r.nextInt(2), argb(a * .5, v << 16 | v << 8 | v)); } }
            case "vhs" -> { for (int y = 0; y < h; y += 3) g.fill(0, y, w, y + 1, argb(a * .3, 0)); int y = (int) (h * (t * .13 % 1.2)); g.fill(0, y - 14, w, y, argb(a * .12, 0xFFFFFF)); g.fill(0, 0, 3, h, argb(a * .35, 0xFF2050)); g.fill(w - 3, 0, w, h, argb(a * .35, 0x20C0FF)); }
            case "glitch" -> { for (int i = 0; i < 16; i++) { int y = r.nextInt(h), k = 1 + r.nextInt(9), x = r.nextInt(w), l = w / 8 + r.nextInt(w / 2); g.fill(x, y, x + l, y + k, argb(a * (.12 + r.nextDouble() * .3), new int[]{0xFF2B6A, 0x21E6FF, 0xFFFFFF, 0x7A2BFF, 0x000000}[r.nextInt(5)])); } for (int i = 0; i < 30; i++) { int x = r.nextInt(w), y = r.nextInt(h), k = 3 + r.nextInt(8); g.fill(x, y, x + k * 2, y + k, argb(a * .45, r.nextBoolean() ? 0x21E6FF : 0xFF2B6A)); } }
            case "rain" -> { edges(g, w, h, 0x0A1630, a * .5, .4); Glow.begin(g); for (int i = 0; i < 130; i++) { double x = r.nextDouble() * w * 1.2, f = (t * (1.3 + r.nextDouble() * .7) + r.nextDouble()) % 1, y = f * h * 1.2 - h * .1, l = 12 + r.nextDouble() * 16; Glow.line(x - f * 40, y, x - f * 40 - l * .22, y + l, 1.6, 0x9CC8FF, .1 * a, .55 * a); } Glow.end(); }
            case "snow" -> { for (int i = 0; i < 110; i++) { double x = r.nextDouble() * w, f = (t * (.05 + r.nextDouble() * .1) + r.nextDouble()) % 1, k = 1 + r.nextDouble() * 2.4; Styles.pen(g).oval(x + Math.sin(t + i) * 14, f * h * 1.05, k, k, argb(a * .85, 0xFFFFFF)); } }
            case "petals" -> { for (int i = 0; i < 70; i++) { double x = r.nextDouble() * w, f = (t * (.08 + r.nextDouble() * .1) + r.nextDouble()) % 1, k = 2 + r.nextDouble() * 2.5, q = t * 2 + i; Styles.pen(g).oval(x + Math.sin(t + i) * 24 - f * 50, f * h * 1.06, k * (.5 + .5 * Math.abs(Math.cos(q))), k * .6, argb(a * .85, i % 3 == 0 ? 0xFFD6E8 : 0xFF9CC4)); } }
            case "hearts" -> { for (int i = 0; i < 26; i++) { double x = r.nextDouble() * w, f = (t * (.06 + r.nextDouble() * .1) + r.nextDouble()) % 1; Highway.text(g, "\u2764", x + Math.sin(t * 1.5 + i) * 10, h * (1.05 - f * 1.1), 1 + r.nextDouble() * 1.4, argb(a * (1 - f) + .05, i % 2 == 0 ? 0xFF5C9E : 0xFF8AC0)); } }
            case "stars" -> { Glow.begin(g); for (int i = 0; i < 70; i++) { double x = r.nextDouble() * w, y = r.nextDouble() * h, k = .5 + .5 * Math.sin(t * (1 + r.nextDouble() * 3) + i), s = 2 + r.nextDouble() * 4; Glow.spot(x, y, s, 0xFFF3C0, a * k); Glow.line(x - s * 2, y, x + s * 2, y, 1.2, 0xFFFFFF, a * k * .6); Glow.line(x, y - s * 2, x, y + s * 2, 1.2, 0xFFFFFF, a * k * .6); } Glow.end(); }
            case "fire" -> {
                Glow.begin(g);
                double flick = .85 + .15 * Math.sin(t * 9) * Math.sin(t * 5.3);
                Glow.quad(0, h, a * .75 * flick, w, h, a * .75 * flick, w, h * .72, 0, 0, h * .72, 0, 0xFF4A10);
                for (int i = 0; i < 90; i++) { // puffs that shrink as they rise
                    double x = r.nextDouble() * w, f = (t * (.45 + r.nextDouble() * .5) + r.nextDouble()) % 1, size = h * (.05 + r.nextDouble() * .06) * (1 - f * .8);
                    Glow.spot(x + Math.sin(t * 3 + i) * 7 * f, h * 1.01 - f * h * (.16 + r.nextDouble() * .16), size * .7, size * 1.25, f < .3 ? 0xFFB040 : f < .6 ? 0xFF7A1E : 0xE0300C, a * .6 * (1 - f));
                    if (i % 4 == 0) Glow.spot(x + Math.sin(t * 2 + i) * 14, h - f * h * .55, 1.6, 0xFFD27A, a * (1 - f));
                }
                Glow.end();
            }
            case "glow" -> { double k = a * (.35 + .35 * p); int c = new int[]{Highway.PINK, Highway.CYAN, Highway.LIME, 0xB26BFF}[Math.floorMod((int) Math.floor(beat / 4), 4)]; Glow.begin(g); Glow.quad(0, h, k, w, h, k, w, h * .4, 0, 0, h * .4, 0, c); Glow.quad(0, 0, k * .6, w, 0, k * .6, w, h * .3, 0, 0, h * .3, 0, c); Glow.end(); }
            case "spotlight" -> light(g, w * .3, h * .5, h * .42, a, w, h);
            case "grey" -> g.fill(0, 0, w, h, argb(a * .45, 0x707078));
            case "sepia" -> g.fill(0, 0, w, h, argb(a * .38, 0x7A4E1C));
            default -> { }
        }
        g.flush();
    }

    /** In front of everything. */
    void front(GuiGraphics g, int w, int h) {
        if (flash > .01) g.fill(0, 0, w, h, argb(flash * .55, flashColor));
        if (textAge < textFor && !text.isBlank()) {
            var f = Minecraft.getInstance().font;
            List<String> l = new ArrayList<>();
            f.getSplitter().splitLines(text, (int) (w * .5), net.minecraft.network.chat.Style.EMPTY).stream().limit(3).forEach(x -> l.add(x.getString()));
            double a = Math.min(1, textAge / .12) * Math.min(1, (textFor - textAge) / .25);
            for (int i = 0; i < l.size(); i++) Overdrive.big(g, l.get(i), w * .5, h * .2 + i * 17, 1.6, argb(a, 0xFFFFFF), 0x12101E);
        }
        if (sectionAge < 2.4 && !section.isBlank()) { double a = Math.min(1, sectionAge / .2) * Math.min(1, (2.4 - sectionAge) / .5); g.pose().pushPose(); g.pose().translate(0, h - 13, 0); g.drawString(Minecraft.getInstance().font, section, (int) (10 - 30 * Math.max(0, 1 - sectionAge / .2)), 0, Math.max(10, (int) (a * 255)) << 24 | 0xD8D0FF, true); g.pose().popPose(); }
    }
}
