package dev.rhythmmod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Rails;
import dev.rhythmmod.song.Song;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The rail shooter: a handcar on a track that goes through one place after another, and lamps to shoot on the beat. */
final class Ride {
    /** What it looks like somewhere: sky from top to bottom, ground, what glows, and what stands beside the track. */
    private enum Place {
        DUSK(0x1D1748, 0xFF8B5C, 0x2B2140, 0xFFC27A, 1), COUNTRY(0x3F97DE, 0xD6ECFF, 0x4F8C3E, 0xFFF0A0, 1), CITY(0x090A22, 0x53307F, 0x161430, 0x5AE0FF, 1), TUNNEL(0x08070C, 0x141118, 0x17141B, 0xFFB054, 1),
        STORM(0x10141F, 0x45525F, 0x1D2822, 0xBFD8FF, 1), SKY(0x3A72C8, 0xFFDCEB, 0xFFFFFF, 0xFFF3B0, 0), SPACE(0x04030C, 0x1B1040, 0x0A0818, 0xC48CFF, 0), DAWN(0x5B69B4, 0xFFCF9C, 0x5C7848, 0xFFE2A0, 1);
        final int top, low, ground, glow;
        final double solid;
        Place(int top, int low, int ground, int glow, double solid) { this.top = top; this.low = low; this.ground = ground; this.glow = glow; this.solid = solid; }
    }
    private static final Place[] TOUR = {Place.DUSK, Place.CITY, Place.SKY, Place.COUNTRY, Place.TUNNEL, Place.SPACE, Place.STORM, Place.DAWN};
    /** how far it goes in a beat */
    private static final double STEP = 7, SLOT = 5, SEE = 118;

    private final GuiGraphics g;
    private final Styles pen;
    private final Session.Player p;
    private final Song song;
    private final Rails rails;
    private final double t, show, x0, y0, x1, y1, cx, cy, h, beat, z0, f, eyeX, eyeY;
    private final boolean mine, boost;
    private final long now = System.nanoTime();
    private final Place here, next;
    private final double turn;
    private final double[] stops;
    private final Place[] places;
    private final int fog;
    private final double roll, slopeX, slopeY;

    Ride(GuiGraphics g, Session.Player p, Song song, double t, double show, double x0, double y0, double x1, double y1, boolean mine) {
        this.g = g; pen = Styles.pen(g); this.p = p; this.song = song; this.t = t; this.show = show; this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1; this.mine = mine;
        cx = (x0 + x1) / 2; cy = (y0 + y1) / 2; h = Math.min((y1 - y0) / 2, (x1 - x0) / 2.5);
        rails = Session.rails(p);
        beat = song.beatAt(t);
        boost = p.run.boosting(t);
        z0 = beat * STEP + 400;
        f = h * 1.2;
        boolean me = mine && Aim.on && !Session.auto && p == Session.me;
        double[] e = me ? new double[]{Aim.x, Aim.y} : rails.eye(t, show);
        eyeX = e[0]; eyeY = e[1];
        List<Cue> l = song.cues.stream().filter(c -> c.type().equals("ride") && java.util.Arrays.stream(Place.values()).anyMatch(q -> q.name().equalsIgnoreCase(c.text()))).toList();
        stops = l.stream().mapToDouble(c -> song.beatAt(c.time())).toArray();
        places = l.stream().map(c -> Place.valueOf(c.text().toUpperCase(java.util.Locale.ROOT))).toArray(Place[]::new);
        here = place(beat); next = place(beat + 3);
        double k = 0;
        if (here != next) { double a = beat, b = beat + 3; for (int i = 0; i < 9; i++) { double m = (a + b) / 2; if (place(m) == here) a = m; else b = m; } k = Math.max(0, Math.min(1, 1 - (a - beat) / 3)); }
        turn = k;
        fog = mix(here.low, next.low, turn);
        slopeX = (way(z0 + 1) - way(z0 - 1)) / 2; slopeY = (rise(z0 + 1) - rise(z0 - 1)) / 2;
        roll = Config.now.effects > 1 ? -(way(z0 + 14) - 2 * way(z0) + way(z0 - 14)) * .035 : 0;
    }

    /** Where the ride is at a beat: songs may say so, others go on a tour. */
    private Place place(double b) {
        Place q = null;
        for (int i = 0; i < stops.length; i++) if (q == null || stops[i] <= b + .01) q = places[i];
        if (q != null) return q;
        return TOUR[Math.floorMod((int) Math.floor(Math.max(0, b) / 64) + (song.title.hashCode() & 7), TOUR.length)];
    }
    private static double way(double z) { return 10 * Math.sin(z * .019) + 4.5 * Math.sin(z * .043 + 1); }
    private static double rise(double z) { return 2.6 * Math.sin(z * .027) + 1.1 * Math.sin(z * .061 + 2); }
    private static int mix(int a, int b, double f) { f = Math.max(0, Math.min(1, f)); int o = 0; for (int s = 0; s < 24; s += 8) o |= (int) ((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * f) << s; return o; }
    private static int argb(double a, int rgb) { return (int) (Math.max(0, Math.min(1, a)) * 255) << 24 | rgb & 0xFFFFFF; }
    private static double noise(long i, int k) { long q = i * 0x9E3779B97F4A7C15L + k * 0xC2B2AE3D27D4EB4FL; q ^= q >>> 29; q *= 0xBF58476D1CE4E5B9L; q ^= q >>> 32; return (q >>> 11) / (double) (1L << 53); }

    /** A place beside the track on the screen: how far to the right of it, how high above it, how far ahead. */
    private double[] at(double side, double up, double d) {
        double q = Math.max(.8, d), X = way(z0 + d) - way(z0) - slopeX * d + side, Y = rise(z0 + d) - rise(z0) - slopeY * d * .7 + up - 2.5;
        double sx = f * X / q, sy = -f * Y / q, c = Math.cos(roll), s = Math.sin(roll);
        return new double[]{cx - Math.max(-.3, Math.min(.3, eyeX * .04)) * h + sx * c - sy * s, cy + Rails.GONE * h - eyeY * .03 * h + sx * s + sy * c};
    }
    private double haze(double d) { return Math.pow(Math.max(0, Math.min(1, d / SEE)), 1.3); }
    private int far(int c, double d) { return 0xFF000000 | mix(c, fog, haze(d)); }
    private void flat(double[] a, double[] b, double[] c, double[] d, int col) { pen.quad(a[0], a[1], b[0], b[1], c[0], c[1], d[0], d[1], col); }
    /** A box: the side that looks at us, the one that looks at the track, and its top or bottom. */
    private void box(double side, double up, double d, double wide, double tall, double deep, int c) {
        if (d < 1.2) return;
        double l = side - wide / 2, r = side + wide / 2, e = d + deep;
        double[] a = at(l, up, d), b = at(r, up, d), q = at(r, up + tall, d), s = at(l, up + tall, d);
        if (side > wide / 2) flat(a, s, at(l, up + tall, e), at(l, up, e), far(mix(c, 0, .28), d)); else if (side < -wide / 2) flat(b, q, at(r, up + tall, e), at(r, up, e), far(mix(c, 0, .28), d));
        if (up + tall < 2.4) flat(s, q, at(r, up + tall, e), at(l, up + tall, e), far(mix(c, 0xFFFFFF, .22), d)); else if (up > 2.6) flat(a, b, at(r, up, e), at(l, up, e), far(mix(c, 0, .5), d));
        flat(a, b, q, s, far(c, d));
    }

    void draw() {
        sky();
        double ground = here.solid + (next.solid - here.solid) * turn;
        if (ground > .02) land(ground);
        long first = (long) Math.floor(z0 / SLOT);
        int slots = (int) (SEE / SLOT);
        for (int i = slots; i >= 0; i--) {
            double d = (first + i) * SLOT - z0;
            track(d, d + SLOT);
            if (d > 1 || d + SLOT > 1 && place((d + z0 - 400) / STEP) == Place.TUNNEL) beside(first + i, d);
        }
        boolean tunnel = here == Place.TUNNEL && turn < .5;
        if (!tunnel && Config.now.cover > .5) pen.rect(x0, y0, x1, y1, argb((Config.now.cover - .5) * .9, 0x050409));
        g.flush();
        lamps();
        car();
        aim();
    }

    private void sky() {
        int a = 0xFF000000 | mix(here.top, next.top, turn), b = 0xFF000000 | fog;
        double line = cy + Rails.GONE * h + h * .1;
        pen.quad(x0, y0, a, x1, y0, a, x1, line, b, x0, line, b);
        pen.rect(x0, line, x1, y1, b);
        Place q = turn > .5 ? next : here;
        double w = x1 - x0, drift = way(z0) * -4 - slopeX * h * .9;
        if (q == Place.DUSK || q == Place.CITY || q == Place.SPACE || q == Place.STORM) {
            int n = q == Place.SPACE ? 150 : q == Place.STORM ? 0 : 70;
            for (int i = 0; i < n; i++) {
                double px = x0 + ((noise(i, 1) * w + drift * .4) % w + w) % w, py = y0 + noise(i, 2) * (q == Place.SPACE ? y1 - y0 : line - y0 - 20), k = (.35 + .65 * noise(i, 3)) * (.7 + .3 * Math.sin(now / 4e8 + i * 3)), s = i % 9 == 0 ? 1.2 : .6;
                pen.rect(px - s, py - s, px + s, py + s, argb(k, i % 5 == 0 ? q.glow : 0xFFFFFF));
            }
        }
        Glow.begin(g);
        double sx = cx + drift, sy = line - h * .3;
        switch (q) {
            case DUSK -> { Glow.spot(sx, line - h * .06, h * 1.3, 0xFF7A4A, .5); Glow.spot(sx, line - h * .06, h * .5, 0xFFD08A, .8); }
            case DAWN -> { Glow.spot(sx, line - h * .16, h * 1.5, 0xFFC080, .55); Glow.spot(sx, line - h * .16, h * .4, 0xFFFFE0, .95); }
            case COUNTRY, SKY -> Glow.spot(sx + h * .9, y0 + h * .3, h * .55, 0xFFFFF0, .8);
            case CITY -> Glow.spot(sx, line, h * 1.6, h * .5, 0xB05AFF, .45);
            case SPACE -> { Glow.spot(sx - h, sy, h * 1.2, h * .5, 0x7A3AC8, .4); Glow.spot(sx + h * .8, sy + h * .5, h * .9, h * .5, 0x2A6AD8, .35); }
            case STORM -> { long s = (long) Math.floor(beat / 8); double age = (beat / 8 - s) * 8; if (Config.now.effects > 1 && noise(s, 4) < .7 && age < .7) { double k = 1 - age / .7; Glow.spot(cx + (noise(s, 5) - .5) * w * .8, y0 + h * .2, h * 1.4, 0xDCE8FF, .4 * k); double bx = cx + (noise(s, 5) - .5) * w * .8; Glow.bolt(bx, y0, bx + (noise(s, 6) - .5) * h * .5, line, h * .06, s, 1.6, 0xBFD8FF, k); } }
            default -> { }
        }
        Glow.end();
        if (q == Place.DUSK) { pen.oval(sx, line - h * .1, h * .26, h * .26, 0xFFFFE0A8, 0xFFFFB06A); for (int i = 0; i < 4; i++) pen.rect(sx - h * .28, line - h * (.02 + i * .055), sx + h * .28, line - h * (.005 + i * .055), 0xFF000000 | mix(0xFF9A62, fog, .4)); }
        if (q == Place.SPACE) { pen.oval(sx + h * 1.05, y0 + h * .45, h * .2, h * .2, 0xFFE8B070, 0xFF9A4A50); pen.arc(sx + h * 1.05, y0 + h * .45, h * .33, h * .075, h * .03, 0, Math.PI * 2, 0xC0FFE0B0); }
        // hills or roofs along the horizon
        if (q == Place.TUNNEL || q == Place.SPACE || q == Place.SKY) return;
        for (int l = 0; l < 2; l++) {
            int c = 0xFF000000 | mix(mix(q.ground, 0x101020, .25), fog, l == 0 ? .62 : .4);
            double s = h * (l == 0 ? .16 : .11), off = drift * (l == 0 ? .8 : 1.1);
            for (int i = (int) Math.floor((x0 - cx - off) / s) - 1; cx + off + i * s < x1; i++) {
                double tall = q == Place.CITY ? h * (.08 + .3 * noise(i, 9 + l) * (l == 0 ? 1 : .7)) : Math.floor(h * (.1 + .07 * Math.sin(i * .7 + l * 2) + .05 * noise(i, 9 + l)) * (l == 0 ? 1 : .6) / 4) * 4;
                pen.rect(cx + off + i * s, line - tall, cx + off + (i + 1) * s + .5, line + 3, c);
            }
        }
    }

    /** The ground, in stripes, so you see how fast it goes. */
    private void land(double a) {
        int c = mix(here.ground, next.ground, turn);
        long k = (long) Math.floor(z0 / 6);
        for (int i = (int) (SEE / 6); i >= 0; i--) {
            double d = Math.max(1, (k + i) * 6 - z0), e = (k + i + 1) * 6 - z0;
            if (e <= 1) continue;
            int q = mix((k + i) % 2 == 0 ? c : mix(c, 0, .13), fog, haze(d));
            double[] l = at(-70, -.5, d), r = at(70, -.5, d), l2 = at(-70, -.5, e), r2 = at(70, -.5, e);
            pen.quad(l[0], l[1], r[0], r[1], r2[0], r2[1], l2[0], l2[1], argb(a, q));
        }
    }

    private void track(double a, double b) {
        double from = Math.max(1, a);
        if (b <= from) return;
        Place q = place((z0 + a - 400) / STEP);
        boolean neon = q == Place.SPACE;
        double pulse = Math.exp(-(beat - Math.floor(beat)) * 5);
        if (q.solid == 0) box(0, -.62, a, 1.7, .3, SLOT * .3, neon ? 0x2A1E58 : 0x8A6A4A);
        else flat(at(-1.7, -.42, from), at(1.7, -.42, from), at(1.7, -.42, b), at(-1.7, -.42, b), far(mix(q.ground, 0x6A625C, .45), from));
        for (int i = 2; i >= 0; i--) { double d = a + i * SLOT / 3; if (d > 1 && d < 75) flat(at(-1.35, -.32, d), at(1.35, -.32, d), at(1.35, -.32, d + .55), at(-1.35, -.32, d + .55), far(neon ? mix(0x3A2A7A, q.glow, pulse * .5) : 0x5E4532, d)); }
        for (int s = -1; s <= 1; s += 2) {
            int c = neon ? mix(q.glow, 0xFFFFFF, .3 + pulse * .4) : boost ? Overdrive.GOLD : mix(0xB9BCC8, q.glow, .25 + pulse * .35);
            for (int i = 1; i >= 0; i--) { double u = a + i * SLOT / 2, v = u + SLOT / 2; if (v <= 1) continue; u = Math.max(1, u); flat(at(s - .09, -.12, u), at(s + .09, -.12, u), at(s + .09, -.12, v), at(s - .09, -.12, v), far(c, u)); double e = s > 0 ? s - .09 : s + .09; flat(at(e, -.12, u), at(e, -.32, u), at(e, -.32, v), at(e, -.12, v), far(mix(c, 0, .5), u)); }
        }
    }

    /** What stands along the track here. The same thing every time you pass. */
    private void beside(long slot, double d) {
        Place q = place((slot * SLOT - 400) / STEP);
        if (q == Place.TUNNEL) {
            boolean lamp = slot % 2 == 0;
            int c = lamp ? 0x3A3440 : 0x2C2732;
            double w = 6.4, top = 7.4, e = d + SLOT;
            if (d < 1) { d = 1; lamp = false; }
            for (int s = -1; s <= 1; s += 2) { flat(at(s * w, -.5, d), at(s * w, 4.8, d), at(s * w, 4.8, e), at(s * w, -.5, e), wall(c, d)); flat(at(s * w, 4.8, d), at(s * 3.4, top, d), at(s * 3.4, top, e), at(s * w, 4.8, e), wall(mix(c, 0, .2), d)); }
            flat(at(-3.4, top, d), at(3.4, top, d), at(3.4, top, e), at(-3.4, top, e), wall(mix(c, 0, .35), d));
            if (lamp) for (int s = -1; s <= 1; s += 2) { double[] a = at(s * 6.3, 4, d), b = at(s * 6.3, 4, d + 1.4); double k = Math.exp(-(beat - Math.floor(beat)) * 4); flat(at(s * 6.3, 3.7, d), at(s * 6.3, 4.2, d), at(s * 6.3, 4.2, d + 1.4), at(s * 6.3, 3.7, d + 1.4), far(mix(q.glow, 0xFFFFFF, .3 * k), d * .5)); }
            return;
        }
        for (int s = -1; s <= 1; s += 2) {
            double r = noise(slot, 30 + s), n = noise(slot, 40 + s), m = noise(slot, 50 + s);
            switch (q) {
                case DUSK, COUNTRY, STORM, DAWN -> {
                    if (slot % 3 == 0 && s > 0) { box(4.6, -.5, d, .22, 5.2, .22, 0x5A4334); box(4.6, 4.1, d, 1.7, .2, .2, 0x5A4334); }
                    else if (r < .62) {
                        double x = s * (6.5 + n * 17), big = .8 + m * .9;
                        int leaf = q == Place.DUSK ? 0x5A3A5E : q == Place.STORM ? 0x274034 : q == Place.DAWN ? 0x7A8A48 : m < .3 ? 0x6AA83E : 0x3F7F38;
                        box(x, -.5, d, .6 * big, 2.2 * big, .6, 0x5C4230); box(x, 1.2 * big, d - .6, 2.6 * big, 1.7 * big, 2.2, leaf); box(x, 2.9 * big, d - .3, 1.6 * big, 1.1 * big, 1.5, mix(leaf, 0xFFFFFF, .08));
                    } else if (r < .7 && q == Place.COUNTRY) { double x = s * (7 + n * 6); box(x, .2, d, 1.7, .9, .8, 0x3C2A22); box(x - s * 1, .6, d, .6, .7, .6, 0xE8E0D8); } // cows
                    else if (r < .8 && q == Place.DAWN) { double x = s * (9 + n * 8); box(x, -.5, d, 4, 2.6, 3, 0xD8C8A8); box(x, 2.1, d - .3, 4.7, .9, 3.6, 0xA0483A); box(x - s * .8, .5, d - .05, .8, .9, .1, 0xFFE9A0); }
                }
                case CITY -> {
                    double x = s * (8 + n * 7), tall = 4 + m * 15, wide = 3.6 + r * 2.5;
                    int c = mix(0x1C1A3C, 0x3A2860, n);
                    box(x, -.5, d, wide, tall, SLOT * .85, c);
                    if (d < 80 && d > 2) for (double v = 1; v < tall - 1.4; v += 1.7) { double face = x - s * wide / 2; for (int i = 0; i < 2; i++) if (noise(slot * 31 + (long) (v * 10) + i, s + 3) < .55) { double e = d + .7 + i * 2; int l = far(noise(slot + i, (int) (v * 10)) < .3 ? q.glow : 0xFFD890, d * .8); flat(at(face, v, e), at(face, v + .8, e), at(face, v + .8, e + 1.1), at(face, v, e + 1.1), l); } }
                    if (slot % 6 == 0 && s > 0) for (int i = -1; i <= 1; i += 2) { box(i * 4.4, -.5, d, .2, 4.8, .2, 0x55506A); }
                }
                case SKY -> { if (r < .5) { double x = s * (6 + n * 24), y = -5 + m * 11; box(x, y, d, 4 + n * 4, 1.2, 3, 0xFFFFFF); box(x + 1, y + 1.2, d + .5, 2.4, .8, 2, 0xFFFFFF); } else if (r < .64) { double x = s * (8 + n * 10), y = -4 + m * 3; box(x, y, d, 5, 1, 4, 0x8A6244); box(x, y + 1, d, 5, .5, 4, 0x6CBF4A); box(x, y + 1.5, d + 1.5, .5, 1.6, .5, 0x6A4A34); box(x, y + 2.6, d + 1, 2, 1.4, 1.6, 0xFFA8C8); } }
                case SPACE -> { if (r < .35) { double x = s * (6 + n * 20), y = -5 + m * 13, b = .6 + n * 1.6; box(x, y, d, b, b, b, mix(0x5A4A7A, 0x8A6A8A, m)); } }
                default -> { }
            }
        }
        if (q == Place.SPACE && slot % 4 == 0 || q == Place.SKY && slot % 8 == 0) { // rings to go through
            double k = Math.exp(-(beat - Math.floor(beat)) * 4);
            int n = 10;
            for (int i = 0; i < n; i++) { double a = i * 2 * Math.PI / n, b = (i + 1) * 2 * Math.PI / n; double[] u = at(Math.cos(a) * 5.4, 2.4 + Math.sin(a) * 5.4, d), v = at(Math.cos(b) * 5.4, 2.4 + Math.sin(b) * 5.4, d); pen.line(u[0], u[1], v[0], v[1], Math.max(.6, f * .16 / d), argb(.9 * (1 - haze(d)), mix(q.glow, 0xFFFFFF, k * .7))); }
        }
    }
    private int wall(int c, double d) { return 0xFF000000 | mix(mix(c, 0xFFB054, .16 * Math.exp(-d * .05)), 0x050408, Math.min(1, d / 90)); }

    // ---------------------------------------------------------------- what to shoot

    private static final int GREEN = 0x5CFF8A;
    private double sx(double x) { return cx + x * h; }
    private double sy(double y) { return cy + y * h; }

    private void lamps() {
        List<Note> notes = p.run.notes;
        if (p.gone == null || p.gone.length != notes.size()) { p.gone = new long[notes.size()]; for (int i = 0; i < p.gone.length; i++) if (!p.run.waiting(i) && !p.run.holds(i)) p.gone[i] = 1; }
        int from = p.run.first(), to = from;
        while (from > 0 && notes.get(from - 1).time() > t - 12000) from--;
        while (to < notes.size() && notes.get(to).time() < t + show * 1.02) to++;
        double r = Rails.SIZE * h;
        // which way it goes: a faint line from each to the next
        for (int i = from, was = -1; i < to; i++) {
            Note n = notes.get(i);
            if (n.kind().avoid() || p.run.echo(i) || !p.run.waiting(i) && !p.run.holds(i)) continue;
            if (was >= 0 && n.time() - notes.get(was).end() < 900 && p.veil < .3) {
                double[] a = spot(was, notes.get(was).end()), b = spot(i, t);
                double l = Math.hypot(b[0] - a[0], b[1] - a[1]) * h, k = .34 * (1 - far(i));
                for (double q = r * a[2] * 1.3; q < l - r * b[2] * 1.3; q += 7) { double e = q / l, x = sx(a[0] + (b[0] - a[0]) * e), y = sy(a[1] + (b[1] - a[1]) * e); pen.rect(x - .8, y - .8, x + .8, y + .8, argb(k, 0xFFFFFF)); }
            }
            was = i;
        }
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (p.run.echo(i)) continue;
            double[] a = spot(i, t);
            double x = sx(a[0]), y = sy(a[1]), s = r * a[2], left = (n.time() - t);
            boolean holding = p.run.holds(i);
            if (p.run.waiting(i)) lamp(i, n, x, y, s, left);
            else if (holding) held(i, n, x, y, r);
            else if (p.run.missed(i)) { double age = (t - n.time() - 165) / 1000; if (age < .7 && age > -.2) dead(x, y + Math.max(0, age * age) * h * 1.4, s, 1 - Math.max(0, age) / .7); }
            if (!p.run.waiting(i) && !p.run.missed(i) && !p.run.passed(i) && p.gone[i] == 0) { // just now
                p.gone[i] = now;
                boolean bang = n.kind().avoid();
                Glow.burst(p.sparks, x, y, bang ? 0xFF3B4E : GREEN, r, boost || bang);
                p.shots.add(new double[]{x, y, now, bang ? 2 : 1});
                p.lastX = a[0]; p.lastY = a[1];
            }
            long g0 = p.gone[i];
            if (g0 > 1 && !holding && !n.kind().avoid()) { double age = (now - g0 - (long) (n.length() * 1e6)) / 1e9; if (age < .45) green(x, y, r * (1 + Math.max(0, age) * .5), 1 - Math.max(0, age) / .45); }
        }
    }
    private double far(int i) { return Math.max(0, Math.min(1, Styles.far(p.run.notes.get(i), t, show))); }
    private double[] spot(int i, double when) { return rails.at(i, p.run.waiting(i) ? Styles.far(p.run.notes.get(i), t, show) : 0, when); }

    private void lamp(int i, Note n, double x, double y, double s, double left) {
        double d = Styles.far(n, t, show), k = Math.min(1, (1.02 - d) / .15) * Styles.seen(p, n, Math.max(0, d));
        if (k <= .02 || s < 1) return;
        boolean avoid = n.kind().avoid();
        int c = Styles.tone(n, Highway.color(n.lane(), p.part.lanes));
        if (avoid) { pen.badge(n.kind(), x, y, s * .8, k); return; }
        if (n.length() > 0) { // where it's going to go
            for (int q = 1; q <= 14; q++) { double[] a = rails.at(i, Math.max(0, d), n.time() + n.length() * q / 14); double w = Math.max(.8, s * .12) * (q == 14 ? 2 : 1); pen.oval(sx(a[0]), sy(a[1]), w, w, argb(k * .7, c)); }
        }
        Glow.begin(g); Glow.spot(x, y, s * 2.1, c, .5 * k); Glow.end();
        housing(x, y, s, k);
        pen.oval(x, y, s * .74, s * .74, argb(k, mix(c, 0xFFFFFF, .45)), argb(k, mix(c, 0, .1)));
        pen.oval(x - s * .22, y - s * .26, s * .2, s * .14, argb(k * .85, 0xFFFFFF));
        if (n.kind() != Kind.NORMAL && n.kind() != Kind.QUIET) pen.badge(n.kind(), x, y, s * .5, k);
        else if (n.length() > 0) { pen.circle(x, y, s * .42, s * .1, argb(k, 0xFFFFFF)); }
        // the ring that says when
        if (left < 950) {
            double q = Math.max(0, left) / 950, w = Math.max(1.1, h * .012), rr = s * (1 + 2.1 * q);
            boolean ready = Math.abs(left) < 60;
            pen.circle(x, y, rr, ready ? w * 1.9 : w, argb(k * (1 - q * .55), ready ? 0xFFFFFF : c));
        }
    }
    private void housing(double x, double y, double s, double k) {
        pen.rect(x - s * .13, y + s * .8, x + s * .13, y + s * 1.5, argb(k * .9, 0x2A2A38));
        pen.oval(x, y, s * 1.02, s * 1.02, argb(k, 0x14131E));
        pen.arc(x, y, s * .92, s * .92, s * .12, 0, Math.PI * 2, argb(k, 0x4A4A60));
        pen.arc(x, y - s * .06, s * 1.02, s * 1.02, s * .22, -Math.PI * .86, -Math.PI * .14, argb(k, 0x0A0910)); // its little roof
    }
    private void dead(double x, double y, double s, double k) { housing(x, y, s, k); pen.oval(x, y, s * .74, s * .74, argb(k, 0x3A3844)); pen.line(x - s * .4, y - s * .5, x + s * .1, y + s * .1, s * .08, argb(k, 0x14131E)); pen.line(x + s * .1, y + s * .1, x - s * .1, y + s * .5, s * .08, argb(k, 0x14131E)); }
    private void green(double x, double y, double s, double k) {
        housing(x, y, s, k);
        pen.oval(x, y, s * .74, s * .74, argb(k, 0xE8FFF0), argb(k, GREEN));
        Glow.begin(g); Glow.spot(x, y, s * 3, GREEN, k); Glow.end();
    }
    private void held(int i, Note n, double x, double y, double s) {
        double done = Math.max(0, Math.min(1, (t - n.time()) / n.length()));
        boolean lost = p.run.slipping(n.lane());
        int c = lost ? 0xFF6A5A : GREEN;
        for (int q = 1; q <= 14; q++) if (q / 14.0 > done) { double[] a = rails.at(i, 0, n.time() + n.length() * q / 14); double w = s * .1 * (q == 14 ? 2 : 1); pen.oval(sx(a[0]), sy(a[1]), w, w, argb(.8, 0xFFFFFF)); }
        housing(x, y, s, 1);
        pen.oval(x, y, s * .74, s * .74, argb(1, mix(c, 0xFFFFFF, .5)), argb(1, c));
        pen.arc(x, y, s * 1.28, s * 1.28, s * .16, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * done, argb(1, 0xFFFFFF));
        Glow.begin(g); Glow.spot(x, y, s * 2.4, c, .6 + .2 * Math.sin(now / 3e7)); double[] m = muzzle(); if (!lost) { Glow.line(m[0], m[1], x, y, s * .8, c, .25, .8); Glow.line(m[0], m[1], x, y, s * .2, 0xFFFFFF, .4, .9); } Glow.end();
    }
    private double[] muzzle() { return new double[]{carX(), cy + h * .56 - bob()}; }
    private double carX() { return cx + eyeX * h * .07; }
    private double bob() { double b = beat * 2 - Math.floor(beat * 2); return Math.sin(b * Math.PI) * h * .008; }

    // ---------------------------------------------------------------- you

    private void car() {
        double x = carX(), b = -bob(), top = cy + h * .82 + b, low = cy + h * 1.02 + b, w = h * .3, tilt = roll * h * .25;
        pen.quad(x - w * .8, top - tilt, 0xFF4A4458, x + w * .8, top + tilt, 0xFF4A4458, x + w * 1.05, low + tilt, 0xFF2C2838, x - w * 1.05, low - tilt, 0xFF2C2838);
        for (int i = -2; i <= 2; i++) pen.line(x + i * w * .32, top, x + i * w * .42, low, 1, 0xFF1C1926);
        g.flush();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            var e = mc.player;
            float a = e.yBodyRot, a0 = e.yBodyRotO, yaw = e.getYRot(), yaw0 = e.yRotO, pitch = e.getXRot(), pitch0 = e.xRotO, hd = e.yHeadRot, hd0 = e.yHeadRotO, to = (float) (eyeX * 24), look = (float) (eyeX * 42), up = (float) ((eyeY + .1) * 32);
            e.yBodyRot = e.yBodyRotO = to; e.setYRot(look); e.yRotO = look; e.setXRot(up); e.xRotO = up; e.yHeadRot = e.yHeadRotO = look;
            Quaternionf q = new Quaternionf().rotateZ((float) Math.PI), lean = new Quaternionf().rotateX(.22f);
            q.mul(lean);
            float size = (float) (h * .2);
            InventoryScreen.renderEntityInInventory(g, (float) x, (float) (cy + h * .7 + b), size, new Vector3f(0, e.getBbHeight() / 2 + .06f, 0), q, lean, e);
            e.yBodyRot = a; e.yBodyRotO = a0; e.setYRot(yaw); e.yRotO = yaw0; e.setXRot(pitch); e.xRotO = pitch0; e.yHeadRot = hd; e.yHeadRotO = hd0;
            g.flush();
            RenderSystem.clear(256, Minecraft.ON_OSX); // what comes after goes on top
        }
        // the near side of the car, and its handles
        int rail = boost ? Overdrive.GOLD : 0xC8803A;
        for (int s = -1; s <= 1; s += 2) { pen.quad(x + s * w * .8, top - h * .1 + s * tilt, x + s * w * .74, top + s * tilt, x + s * w * 1.0, low + s * tilt, x + s * w * 1.12, low - h * .13 + s * tilt, 0xFF000000 | mix(rail, 0, .35)); pen.line(x + s * w * .8, top - h * .1 + s * tilt, x + s * w * 1.12, low - h * .13 + s * tilt, 2, 0xFF000000 | rail); }
        pen.rect(x - w * 1.12, low - h * .1, x + w * 1.12, y1 + 2, 0xFF000000 | mix(rail, 0, .2));
        pen.rect(x - w * 1.12, low - h * .1, x + w * 1.12, low - h * .085, 0xFF000000 | mix(rail, 0xFFFFFF, .35));
        g.flush();
    }

    private void aim() {
        // what was fired
        double[] m = muzzle();
        p.shots.removeIf(s -> now - s[2] > 1.7e8 || s[2] > now);
        Glow.begin(g);
        for (double[] s : p.shots) { double k = 1 - (now - s[2]) / 1.7e8; int c = s[3] == 1 ? GREEN : s[3] == 2 ? 0xFF3B4E : 0xBFC4E8; double q = s[3] == 0 ? .5 : 1; Glow.line(m[0], m[1], s[0], s[1], h * .07 * k * q, c, .4 * k * q, k * q); Glow.line(m[0], m[1], s[0], s[1], h * .02 * k, 0xFFFFFF, .5 * k * q, k * q); Glow.spot(m[0], m[1], h * .12 * k, c, .8 * k * q); }
        Glow.end();
        // the sight
        double x = sx(eyeX), y = sy(eyeY), r = h * .062, kick = 0;
        for (double[] s : p.shots) kick = Math.max(kick, 1 - (now - s[2]) / 1.7e8);
        boolean over = false;
        List<Note> notes = p.run.notes;
        for (int i = p.run.first(); i < notes.size() && notes.get(i).time() < t + 700; i++) if (p.run.waiting(i) && !p.run.echo(i) && !notes.get(i).kind().avoid()) { double[] a = spot(i, t); if (Math.hypot(a[0] - eyeX, a[1] - eyeY) < Rails.SIZE * a[2] * Aim.help()) { over = true; break; } }
        for (int l = 0; l < p.part.lanes; l++) if (p.run.held(l) && !p.run.slipping(l)) over = true;
        int c = over ? GREEN : 0xFFFFFF;
        r *= 1 + kick * .45;
        for (int pass = 0; pass < 2; pass++) {
            double w = pass == 0 ? 3.6 : 1.7; int q = pass == 0 ? 0xB0000008 : argb(1, c);
            for (int i = 0; i < 4; i++) { double a = Math.PI / 4 + i * Math.PI / 2 + (over ? Math.PI / 4 : 0); pen.arc(x, y, r, r, w, a - .5, a + .5, q); }
            pen.oval(x, y, w * .75, w * .75, q);
        }
        if (mine && t < 9000 && Aim.on && !Session.auto && !Week.waiting()) {
            String[] s = Aim.hint();
            double k = Math.min(1, (9000 - t) / 700);
            Overdrive.big(g, s[0], cx, cy - h * .78, 1.7, argb(k, 0xFFFFFF), 0x1A1430);
            Highway.text(g, s[1], cx, cy - h * .78 + 17, 1, argb(k, 0xE4E0F6));
        }
        // how it went, next to where it went
        if (p.said != null && now - p.saidAt < 520_000_000L) {
            double a = (now - p.saidAt) / 1e9, pop = 1 + .3 * Math.max(0, 1 - a * 9);
            boolean miss = p.said == dev.rhythmmod.song.Run.Judge.MISS;
            int q = switch (p.said) { case SICK -> GREEN; case GOOD -> Highway.LIME; case OK -> Highway.GOLD; case BAD -> 0xFF9A4A; default -> Highway.RED; };
            Overdrive.big(g, p.ouchAt != 0 && now - p.ouchAt < 520_000_000L ? "NOT THAT ONE!" : Styles.Style.RAILS.words[p.said.ordinal()], miss ? cx : sx(p.lastX), miss ? cy + h * .4 : sy(p.lastY) - h * (.17 + a * .1), (miss ? 1.3 : 1.15) * pop, argb((.52 - a) / .2, mix(q, 0xFFFFFF, .25)), mix(q, 0, .82));
        }
        if (p.combo >= 5) { double k = Math.exp(-(beat - Math.floor(beat)) * 5); Overdrive.big(g, String.valueOf(p.combo), cx + h * .55, cy + h * .72, 1.9 + .2 * k, boost ? 0xFFFFE08A : 0xFFFFFFFF, 0x12101E); Highway.text(g, "in a row", cx + h * .55, cy + h * .72 + 13, .9, 0xFFD8D4EE); }
        if (mine) Overdrive.meter(g, cx - h * .55, cy + h * .76, p.run, t, beat);
        if (boost) { Glow.begin(g); for (int s = -1; s <= 1; s += 2) { double[] a = at(s, -.1, 1.4), b = at(s, -.1, 30); Glow.line(a[0], a[1], b[0], b[1], h * .1, Overdrive.GOLD, .8, .2); } Glow.end(); }
    }
}
