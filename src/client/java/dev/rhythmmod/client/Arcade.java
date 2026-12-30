package dev.rhythmmod.client;

import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Run;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.PlayerSkin;

/** Three old arcade games that turned out to be rhythm games: a fight, a tennis match and a climb. */
final class Arcade {
    private final Styles s;
    private final GuiGraphics g;
    private final Session.Player p;
    private final double t, show, x0, y0, x1, y1, w, h, cx, beat, pulse;
    private final int lanes;
    private final boolean mine;
    /** somebody on the other side who plays too */
    private Session.Player foe;
    private final PlayerSkin me, them;
    private final String name;

    Arcade(Styles s) {
        this.s = s; g = s.g; p = s.p; t = s.t; show = s.show; x0 = s.x0; y0 = s.y0; x1 = s.x1; y1 = s.y1; w = x1 - x0; h = y1 - y0; cx = (x0 + x1) / 2; beat = s.beat; pulse = s.pulse(); lanes = s.lanes; mine = s.mine;
        if (p == Session.me) for (Session.Player q : Session.players.values()) if (q.side != p.side && (foe == null || q.part.id.equals("opponent"))) foe = q;
        me = Puppet.of(p.bot && p != Session.me ? null : p);
        String r = Puppet.rival(s.song, p, t);
        them = foe != null && !(foe.bot && !r.equals(Npc.BOT)) ? Puppet.of(foe) : Npc.skinOf(r);
        name = foe != null && !(foe.bot && !r.equals(Npc.BOT)) ? foe.singer.isEmpty() ? foe.name : foe.singer : r;
    }
    private static int argb(double a, int rgb) { return (int) (Math.max(0, Math.min(1, a)) * 255) << 24 | rgb & 0xFFFFFF; }
    private static int mix(int a, int b, double f) { f = Math.max(0, Math.min(1, f)); int o = 0; for (int s = 0; s < 24; s += 8) o |= (int) ((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * f) << s; return o; }
    private static double noise(long i, int k) { long q = i * 0x9E3779B97F4A7C15L + k * 0xC2B2AE3D27D4EB4FL; q ^= q >>> 29; q *= 0xBF58476D1CE4E5B9L; q ^= q >>> 32; return (q >>> 11) / (double) (1L << 53); }
    private static double ease(double f) { f = Math.max(0, Math.min(1, f)); return f * f * (3 - 2 * f); }
    private void back(double a, double b, int top, int low) { s.quad(x0, a, 0xFF000000 | top, x1, a, 0xFF000000 | top, x1, b, 0xFF000000 | low, x0, b, 0xFF000000 | low); }
    private int dir(int lane) { return Performers.dir(lane, lanes); }
    private double end() { return s.notes.isEmpty() ? 0 : s.notes.get(s.notes.size() - 1).end(); }
    private double along() { double a = s.notes.isEmpty() ? 0 : s.notes.get(0).time(); return Math.max(0, Math.min(1, (t - a) / Math.max(1, end() - a))); }
    /** The last lane that was hit, or -1, and how long ago (s). */
    private int latest(Session.Player q) { int b = -1; for (int l = 0; l < q.lit.length; l++) if (q.lit[l] != 0 && (b < 0 || q.lit[l] > q.lit[b])) b = l; return b; }
    private double ago(Session.Player q, int lane) { return lane < 0 || q.lit[lane] == 0 ? 99 : (s.now - q.lit[lane]) / 1e9; }
    private double hurt(Session.Player q) { return q.missedAt == 0 ? 99 : (s.now - q.missedAt) / 1e9; }
    /** Where somebody should be to get everything: from the lane of one note to the next, there just in time. */
    private double along(double at, double hurry) {
        int b = s.first(t - at);
        while (b < s.notes.size() && (s.notes.get(b).time() <= at || s.notes.get(b).kind().avoid())) b++;
        int a = b - 1;
        while (a >= 0 && s.notes.get(a).kind().avoid()) a--;
        double mid = (lanes - 1) / 2.0, from = a < 0 ? 0 : s.notes.get(a).lane() - mid;
        if (b >= s.notes.size()) return from;
        double to = s.notes.get(b).lane() - mid, e = a < 0 ? s.notes.get(b).time() - 900 : s.notes.get(a).end(), len = Math.min(hurry, Math.max(1, s.notes.get(b).time() - e));
        return from + (to - from) * ease((at - (s.notes.get(b).time() - len)) / len);
    }

    // ---------------------------------------------------------------- the fight

    void fight() {
        double floor = y1 - h * .19, size = h * .235, bob = Math.abs(Math.sin(beat * Math.PI)) * h * .008;
        dojo(floor);
        int hit = latest(p), theirs = foe == null ? -1 : latest(foe);
        double ha = ago(p, hit), fa = ago(foe == null ? p : foe, theirs), hu = hurt(p);
        double mx = x0 + w * .17, fx = x0 + w * .84, hx = mx + size * 1.02, ex = fx - size * .7, r = h * .043;
        if (foe == null) fa = 99;
        // whoever throws something just now
        int from = s.first(12000), to = s.last(show * 1.02);
        double throwing = 0;
        int thrown = 3;
        for (int i = from; i < to; i++) { double d = s.d(s.notes.get(i)); if (d > .9 && s.p.run.waiting(i)) { throwing = 1 - Math.abs(d - .97) / .07; thrown = dir(s.notes.get(i).lane()); } }
        boolean over = t > end() + 500, won = over && !Session.failed;
        double fall = won ? ease((t - end() - 500) / 450) : 0;
        // the rows they fly along
        for (int l = 0; l < lanes; l++) {
            double y = row(floor, l);
            s.quad(hx, y - .7, argb(.55, s.color(l)), ex, y - .7, argb(.06, s.color(l)), ex, y + .7, argb(.06, s.color(l)), hx, y + .7, argb(.55, s.color(l)));
        }
        // them
        Puppet f = new Puppet();
        f.prop = Puppet.Prop.GLOVES; f.color = 0x3F7BE8;
        double jolt = ha < .3 && s.p.said != Run.Judge.MISS ? Math.max(0, 1 - Math.abs(ha - .1) / .16) : 0;
        if (fa < .24 && fa <= ha) strike(f, dir2(foe, theirs), 1 - fa / .24, false); else strike(f, thrown, throwing, false);
        f.lean = f.lean - jolt * 16;
        f.headX += (float) (-jolt * .5);
        if (jolt > .3) f.green = f.blue = (float) (1 - jolt * .55);
        if (fall > 0) { f.lean = -88 * fall; f.rightArm = f.leftArm = (float) (-2.6 * fall); f.rightLeg = f.leftLeg = 0; }
        s.oval(fx, floor + 2, size * .5, size * .1, 0x70000000);
        f.draw(g, them, fx + jolt * h * .025 - fall * size * 1.1, floor - bob * (1 - fall) - Math.sin(fall * Math.PI) * size * .5, size, -62);
        // you
        Puppet m = new Puppet();
        m.prop = Puppet.Prop.GLOVES; m.color = 0xE8433F;
        int held = -1;
        for (int l = 0; l < lanes; l++) if (p.run.held(l)) held = l;
        if (won) { m.rightArm = m.leftArm = -2.9f; m.rightArmZ = -.35f; m.leftArmZ = .35f; }
        else if (held >= 0) strike(m, 4, 1, true);
        else strike(m, hit < 0 ? 3 : dir(hit), ha < .26 ? 1 - ha / .26 : 0, true);
        if (hu < .35) { double k = 1 - hu / .35; m.lean -= 20 * k; m.green = m.blue = (float) (1 - .6 * k); }
        s.oval(mx, floor + 2, size * .5, size * .1, 0x70000000);
        double hop = !won && ha < .26 && hit >= 0 && dir(hit) == 2 ? Math.sin(ha / .26 * Math.PI) * size * .3 : won ? Math.abs(Math.sin(beat * Math.PI)) * size * .15 : 0;
        m.draw(g, me, mx - (hu < .35 ? (1 - hu / .35) * size * .2 : 0) + (ha < .2 ? (1 - ha / .2) * size * .12 : 0), floor - bob - hop, size, won ? 20 : 62);
        // where they have to be stopped
        for (int l = 0; l < lanes; l++) {
            double y = row(floor, l), a = s.age(l);
            boolean on = s.pressed(l);
            int c = s.color(l);
            s.oval(hx, y, r * 1.12, r * 1.12, argb(on ? .8 : .5, on ? c : 0x0D0A18));
            s.circle(hx, y, r * 1.2, on ? 3 : 2, argb(1, on ? 0xFFFFFF : c));
            s.sign(hx, y, r * .5, dir(l), argb(on ? 1 : .55, 0xFFFFFF));
            if (a < .18) { double k = 1 - a / .18, q = Math.min(1, a / .1); s.shine(hx, y, r * 3, r * 3, c, k * 1.6); double bx = hx + (ex - hx) * q; s.line(hx, y, bx, y, r * .9 * k, argb(k * .85, mix(c, 0xFFFFFF, .5))); s.shine(bx, y, r * 2.4, r * 2.4, c, k * 1.5); }
            if (a > .08 && a < .24) star(ex, y, r * 2.2 * (1 - (a - .08) / .16), 0xFFF3A8);
            s.spark(l, hx, y, r * 1.6);
            if (s.keys) s.label(l, hx - r * 2.5, y, 1);
        }
        for (int i = to - 1; i >= from; i--) {
            Note n = s.notes.get(i);
            if (s.skip(i, n)) continue;
            double d = s.d(n), y = row(floor, n.lane()), x = hx + (ex - hx) * d;
            boolean hold = p.run.holds(i), miss = p.run.missed(i);
            int c = miss ? 0x6A6678 : s.tone(n);
            if (n.length() > 0 && (!s.hit(i) || hold)) { // a beam, and whoever lets go loses
                double a = hold ? hx : Math.max(x0, x), b = hx + (ex - hx) * Math.min(1, (n.end() - t) / show);
                if (b > a) {
                    double f2 = 1 + .15 * Math.sin(s.now / 3e7);
                    s.rect(a, y - r * .5 * f2, b, y + r * .5 * f2, argb(miss ? .3 : .85, c)); s.rect(a, y - r * .2, b, y + r * .2, argb(miss ? .2 : .9, 0xFFFFFF));
                    s.oval(b, y, r * .5, r * .5, argb(miss ? .3 : 1, c));
                    if (hold) { star(hx + r, y, r * (1.6 + .5 * Math.sin(s.now / 4e7)), 0xFFFFFF); s.shine(hx, y, r * 3.5, r * 3.5, c, 1.4); }
                }
            }
            if (s.hit(i) || x < x0 - r || d > 1) continue;
            if (s.echo(i)) { s.circle(x, y, r, 1.6, argb(1, c)); continue; }
            if (n.kind().avoid()) { s.badge(n.kind(), x, y, r * .85, miss ? .4 : 1); continue; }
            double k = miss ? .4 : Math.min(1, (1 - d) / .08);
            for (int q = 3; q > 0; q--) s.oval(x + q * r * .75, y + Math.sin(s.now / 5e7 + q + i) * r * .12, r * (1 - q * .2), r * (.95 - q * .22), argb(k * (.5 - q * .12), c));
            s.oval(x, y, r * 1.12, r * 1.12, argb(k, mix(c, 0, .65))); s.oval(x, y, r, r, argb(k, mix(c, 0xFFFFFF, .4)), argb(k, c));
            s.sign(x, y, r * .62, dir(n.lane()), argb(k, 0xFFFFFF));
            s.badge(n.kind(), x + r * .9, y - r * .9, r * .45, k);
            if (!miss) s.shine(x, y, r * 1.5, r * 1.5, c, .8);
        }
        // how they're doing
        int all = 0, good = 0;
        for (Note n : s.notes) if (!n.kind().avoid()) all++;
        for (int i = 0; i < 4; i++) good += p.run.counts[i];
        double top = y0 + (foe != null ? h * .15 : h * .05), wide = Math.min(w * .22, 120);
        life(cx - h * .07, top, -wide, p.run.health, "YOU", 0xFFD34A);
        life(cx + h * .07, top, wide, won ? 0 : Math.max(.03, 1 - good / (double) Math.max(1, all)), name, 0xFF8A4A);
        Overdrive.big(g, over ? "KO" : String.valueOf((int) Math.max(0, Math.ceil((end() - t) / 1000))), cx, top + 4, 1.6, 0xFFFFFFFF, 0x3A1010);
        double first = s.notes.isEmpty() ? 0 : s.notes.get(0).time();
        if (t > first - 1300 && t < first - 200 && t > 300) { double a = (t - first + 1300) / 1100; Overdrive.big(g, "FIGHT!", cx, y0 + h * .4, 4 + 2 * Math.max(0, 1 - a * 5), argb((1 - a) * 4, 0xFFE27A), 0x6A1408); }
        if (won && !Week.waiting()) Overdrive.big(g, p.run.counts[4] == 0 ? "PERFECT!" : "K.O.!", cx, y0 + h * .4, 4.6 + 3 * Math.max(0, 1 - (t - end() - 500) / 150), 0xFFFFE27A, 0x6A1408);
        s.edges = new double[][]{{x0, floor, x1, floor}};
        if (!won) s.said(mx + size * 1.9, y0 + h * .3, 1.4);
        if (mine) s.meter(x1 - 28, y1 - 40);
    }
    private int dir2(Session.Player q, int lane) { return lane < 0 ? 3 : Performers.dir(lane, q.part.lanes); }
    /** High punches come in high, sweeps low. */
    private double row(double floor, int lane) {
        double[] high = {.265, .07, .365, .168};
        return floor - h * (lanes == 4 ? high[dir(lane)] : lanes == 2 ? lane == 0 ? .12 : .29 : .07 + .34 * lane / Math.max(1, lanes - 1.0));
    }
    /** A punch, a kick or an uppercut. k = how far it's out; near = the one on the left, who shows us the right arm. */
    private void strike(Puppet q, int d, double k, boolean near) {
        k = Math.max(0, Math.min(1, k * 1.25));
        double sway = Math.sin(beat * Math.PI * 2) * .06;
        double a = -1.05 + sway, b = -1.35 - sway, la = .3, lb = -.3, lean = 6;
        switch (d) {
            case 3 -> { a += (-1.62 - a) * k; b += .5 * k; lean += 12 * k; la += .25 * k; lb -= .25 * k; }
            case 0 -> { b += (-1.62 - b) * k; a += .5 * k; lean += 9 * k; }
            case 2 -> { a += (-2.95 - a) * k; b += .7 * k; lean -= 10 * k; lb -= .5 * k; }
            case 1 -> { la += (-1.45 - la) * k; a += .5 * k; b += .5 * k; lean -= 20 * k; }
            default -> { a += (-1.57 - a) * k; b += (-1.57 - b) * k; lean += 8 * k; la += .2 * k; lb -= .2 * k; }
        }
        q.lean = lean;
        if (near) { q.rightArm = (float) a; q.leftArm = (float) b; q.rightLeg = (float) la; q.leftLeg = (float) lb; } else { q.leftArm = (float) a; q.rightArm = (float) b; q.leftLeg = (float) la; q.rightLeg = (float) lb; }
    }
    private void star(double x, double y, double r, int c) { for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4 + .2, l = i % 2 == 0 ? r * 1.5 : r; s.tri(x + Math.cos(a) * l, y + Math.sin(a) * l, x + Math.cos(a + 1.57) * r * .28, y + Math.sin(a + 1.57) * r * .28, x - Math.cos(a + 1.57) * r * .28, y - Math.sin(a + 1.57) * r * .28, argb(.95, c)); } }
    private void life(double x, double y, double wide, double full, String who, int c) {
        double a = Math.min(x, x + wide), b = Math.max(x, x + wide), e = x + wide * Math.max(0, Math.min(1, full));
        s.rect(a - 2, y - 2, b + 2, y + 9, 0xFFF4EFE0); s.rect(a - 1, y - 1, b + 1, y + 8, 0xFF2A0F14); s.rect(a, y, b, y + 7, 0xFF7A1A22);
        s.quad(Math.min(x, e), y, 0xFF000000 | mix(c, 0xFFFFFF, .45), Math.max(x, e), y, 0xFF000000 | mix(c, 0xFFFFFF, .45), Math.max(x, e), y + 7, 0xFF000000 | c, Math.min(x, e), y + 7, 0xFF000000 | c);
        s.text(who, (a + b) / 2, y + 17, 1, 0xFFFFFFFF);
    }
    /** A roof at sunset, with everybody watching. */
    private void dojo(double floor) {
        double line = floor - h * .07;
        back(y0, line, 0x2A1450, 0xFF7A4A);
        s.oval(cx, line - h * .2, h * .3, h * .3, 0xFFFFD98A, 0xFFFF8A5A);
        for (int l = 0; l < 2; l++) for (int i = 0; i * h * .1 < w + h * .1; i++) { double tall = h * (.08 + .2 * noise(i, 3 + l)) * (l == 0 ? 1.3 : .8), x = x0 + i * h * .1 - l * h * .04; s.rect(x, line - tall, x + h * .1 + .5, line, 0xFF000000 | (l == 0 ? 0xA8486A : 0x5A2A5E)); if (l == 1) for (int k = 0; k < 3; k++) if (noise(i, 20 + k) < .4) s.rect(x + h * (.02 + k * .025), line - tall + h * .02, x + h * (.03 + k * .025), line - tall + h * .035, 0xFFFFD27A); }
        // the gate
        int red = 0xFFA82A2E, dark = 0xFF6A181E;
        for (int k = -1; k <= 1; k += 2) { double x = cx + k * h * .42; s.rect(x - h * .022, line - h * .5, x + h * .022, line + 2, red); s.rect(x + h * .008, line - h * .5, x + h * .022, line + 2, dark); }
        s.quad(cx - h * .58, line - h * .56, cx + h * .58, line - h * .56, cx + h * .54, line - h * .5, cx - h * .54, line - h * .5, red); s.rect(cx - h * .54, line - h * .505, cx + h * .54, line - h * .495, dark); s.rect(cx - h * .46, line - h * .42, cx + h * .46, line - h * .385, red);
        for (int i = 0; i * h * .062 < w; i++) { // the crowd
            double x = x0 + (i + .5) * h * .062, up = Math.abs(Math.sin(beat * Math.PI + noise(i, 7) * .8)) * h * .015 * (1 + noise(i, 8)), y = line - h * (.03 + .02 * noise(i, 9)) - up;
            int c = 0xFF000000 | mix(0x2A1636, 0x54284A, noise(i, 10));
            s.rect(x - h * .018, y - h * .018, x + h * .018, y + h * .018, c); s.rect(x - h * .024, y + h * .018, x + h * .024, line + 1, c);
            if (noise(i, 11) < .25) s.rect(x + h * .018, y - h * .03, x + h * .026, y + h * .03, c);
        }
        s.quad(x0, line, 0xFF6A3E34, x1, line, 0xFF6A3E34, x1, y1, 0xFF2E1A20, x0, y1, 0xFF2E1A20);
        for (int i = -14; i <= 14; i++) s.line(cx + i * h * .11, line, cx + i * h * .34, y1, 1.2, 0x50170A10);
        s.rect(x0, line, x1, line + 1.6, 0xFFB0705A);
        for (int i = 0; i < 7; i++) { // lanterns
            double x = x0 + w * (i + .5) / 7, y = y0 + h * (.1 + .05 * Math.sin((i + .5) / 7 * Math.PI)), sw = Math.sin(beat * Math.PI / 2 + i) * h * .008;
            if (i < 6) { double nx = x0 + w * (i + 1.5) / 7, ny = y0 + h * (.1 + .05 * Math.sin((i + 1.5) / 7 * Math.PI)); s.line(x, y - h * .03, nx, ny - h * .03, 1, 0xA0200C18); }
            s.oval(x + sw, y, h * .02, h * .028, argb(1, mix(0xFFB05A, 0xFFF0B0, pulse * .6)), 0xFFE0522E); s.shine(x + sw, y, h * .05, h * .05, 0xFFA04A, .7 + pulse * .5);
        }
    }

    // ---------------------------------------------------------------- the match

    private double hy, ny;
    private static double near(double d) { return 1 / (1 + 2.1 * Math.max(-.3, d)); }
    private double gy(double d) { return hy + (ny - hy) * near(d); }
    /** how high the ball is on its way here: it bounces once */
    private double high(double d) {
        if (d > .36) { double q = (1 - d) / .64; return Math.max(0, .75 * (1 - q) + 1.5 * q * (1 - q)); }
        double q = (.36 - d) / .36;
        return Math.max(0, .62 * q + 1.1 * q * (1 - q));
    }
    void rally() {
        hy = y0 + h * .2; ny = y1 - h * .1;
        double cw = Math.min(h * .27, w * .74 / lanes), half = Math.max(cw * lanes / 2 + h * .12, h * .62), r = h * .036, up = h * .3, mid = (lanes - 1) / 2.0;
        stadium(half);
        int from = s.first(12000), to = s.last(show * 1.02), hit = latest(p);
        double ha = ago(p, hit), hu = hurt(p);
        // them
        double fs = near(1.04), fx = -.5 * along(t + show, 420) * cw, launch = 0;
        for (int i = from; i < to; i++) { double d = s.d(s.notes.get(i)); if (d > .84) launch = Math.max(launch, 1 - Math.abs(d - .98) / .14); }
        Puppet f = new Puppet();
        f.prop = Puppet.Prop.RACKET; f.color = 0x3F7BE8;
        f.rightArm = (float) (-.5 - 1.7 * launch); f.rightArmZ = (float) (.5 - .9 * launch); f.leftArm = -.3f; f.leftArmZ = -.25f;
        double fstep = Math.sin(beat * Math.PI * 2) * .35; f.rightLeg = (float) fstep; f.leftLeg = (float) -fstep;
        double size = h * .24;
        s.oval(cx + fx * fs, gy(1.04), size * fs * .5, size * fs * .13, 0x60000000);
        f.draw(g, them, cx + fx * fs - size * fs * .45, gy(1.04), size * 1.25 * fs, 0);
        balls(from, to, cw, r, up, mid, true);
        // the net
        double nd = .5, nh = h * .2 * near(nd), nl = cx - half * 1.06 * near(nd), nr = cx + half * 1.06 * near(nd), nb = gy(nd);
        for (double x = nl; x < nr; x += 5) s.rect(x, nb - nh, x + .8, nb, 0x60E8ECF4);
        for (double y = nb - nh; y < nb; y += 5) s.rect(nl, y, nr, y + .8, 0x60E8ECF4);
        s.rect(nl, nb - nh - 2, nr, nb - nh + 1.5, 0xFFF4F6FA); s.rect(nl - 2, nb - nh - 4, nl + 1, nb, 0xFF2A3040); s.rect(nr - 1, nb - nh - 4, nr + 2, nb, 0xFF2A3040);
        // you
        Puppet m = new Puppet();
        m.prop = Puppet.Prop.RACKET; m.color = 0xE8433F;
        double at = along(t, 380), k = ha < .3 ? ease(1 - ha / .3) : 0, lat = (at - mid * 0) * cw, move = (along(t + 40, 380) - along(t - 40, 380)) * 1.6;
        m.rightArm = (float) (-.75 - 1.1 * k); m.rightArmZ = (float) (.85 - 1.5 * k); m.leftArm = (float) (-.3 + .4 * k); m.leftArmZ = -.3f;
        double step = Math.abs(move) > .05 ? Math.sin(s.now / 6e7) * .8 : Math.sin(beat * Math.PI * 2) * .2;
        m.rightLeg = (float) step; m.leftLeg = (float) -step; m.lean = 8; m.tip = Math.max(-14, Math.min(14, move * 12));
        if (hu < .3) m.green = m.blue = .5f;
        double px = cx + lat - size * .7, py = y1 - h * .015;
        s.oval(px, py, size * .5, size * .11, 0x60000000);
        m.draw(g, me, px, py - Math.abs(Math.sin(beat * Math.PI)) * h * .006, size * .84, 180 - move * 25);
        // where they come down
        for (int l = 0; l < lanes; l++) {
            double x = cx + (l - mid) * cw, y = ny - .62 * up, a = s.age(l);
            boolean on = s.pressed(l);
            int c = s.color(l);
            s.oval(x, ny, r * 1.7, r * .5, argb(.35, 0)); s.arc(x, ny, r * 1.7, r * .5, 1.6, 0, Math.PI * 2, argb(.8, c));
            s.oval(x, y, r * 1.35, r * 1.35, argb(on ? .55 : .3, on ? c : 0x0A1020)); s.circle(x, y, r * 1.45, on ? 3 : 2, argb(1, on ? 0xFFFFFF : c));
            s.sign(x, y, r * .55, dir(l), argb(on ? 1 : .5, 0xFFFFFF));
            if (a < .2) { double k = 1 - a / .2; s.shine(x, y, r * 4, r * 4, c, k * 1.6); s.circle(x, y, r * (1.5 + a * 9), 2.5 * k, argb(k, 0xFFFFFF)); }
            s.spark(l, x, y, r * 1.6);
            if (s.keys) s.label(l, x, ny + r * .9, 1);
        }
        balls(from, to, cw, r, up, mid, false);
        s.edges = new double[][]{{cx - half * near(1), gy(1), cx - half, ny}, {cx + half * near(1), gy(1), cx + half, ny}};
        // the board
        double bw = h * .3, by = y0 + h * .055;
        if (foe == null) { s.rect(cx + w * .24 - bw / 2, by - 2, cx + w * .24 + bw / 2, by + 24, 0xF0101826); s.text("RALLY", cx + w * .24, by + 5, .9, 0xFF8FA2C8); s.text(String.valueOf(p.combo), cx + w * .24, by + 15, 1.6, 0xFFFFD34A); }
        s.said(x0 + w * .13, y0 + h * .42, 1.5);
        if (mine) s.meter(x1 - 28, y1 - 40);
    }
    private void balls(int from, int to, double cw, double r, double up, double mid, boolean far) {
        for (int i = to - 1; i >= from; i--) {
            Note n = s.notes.get(i);
            if (s.skip(i, n)) continue;
            double X = (n.lane() - mid) * cw, d = s.d(n), H, F = -.5 * X;
            boolean gone = s.hit(i), hold = p.run.holds(i), miss = p.run.missed(i);
            if (n.kind().avoid() && gone) continue;
            if (gone && !hold) { d = (t - n.end()) / 430; if (d < 0 || d > 1.05) continue; H = .62 * (1 - d) + 2.6 * d * (1 - d) + .3 * d; F = X * .2; } else if (hold) { d = 0; H = high(0); } else H = high(Math.max(0, d));
            if (d > 1.02 || d < -.28) continue;
            if (d > .5 != far) continue;
            double sc = near(d), q = Math.max(0, d), x = cx + (X * (1 - q) + F * q) * sc, g0 = gy(d), y = g0 - H * up * sc, a = miss ? .35 : Math.min(1, (1.04 - d) / .08);
            int c = miss ? 0x7A7A84 : gone ? 0xE8FF6A : s.tone(n);
            if (n.length() > 0 && !gone || hold) { // it spins: a tail as long as it has to be held
                double e = Math.min(1, (n.end() - t) / show);
                double lx = x, ly = y;
                for (int j = 1; j <= 10; j++) { double b = q + (e - q) * j / 10; if (b <= q) break; double bs = near(b), nx = cx + (X * (1 - b) + F * b) * bs, yy = gy(b) - high(b) * up * bs; if (b > .5 == far || !far) s.line(lx, ly, nx, yy, r * .9 * bs, argb(a * .6, c)); lx = nx; ly = yy; }
                if (hold) { s.shine(x, y, r * 4, r * 4, c, 1.4); for (int j = 0; j < 3; j++) s.arc(x, y, r * 1.7, r * 1.7, 2, s.now / 1e8 + j * 2.1, s.now / 1e8 + j * 2.1 + 1.1, argb(1, 0xFFFFFF)); }
            }
            s.oval(x, g0, r * sc * 1.1, r * sc * .35, argb(.4 * a, 0));
            if (s.echo(i)) { s.circle(x, y, r * sc, 1.4, argb(a, c)); continue; }
            if (n.kind().avoid()) { s.badge(n.kind(), x, y, r * sc * 1.1, a); continue; }
            double rr = r * 1.2 * sc;
            if (gone && !hold) for (int j = 1; j < 5; j++) s.oval(x, y + j * rr * .5, rr * (1 - j * .17), rr * (1 - j * .17), argb(.25 * a, c));
            s.oval(x, y, rr * 1.14, rr * 1.14, argb(a, mix(c, 0, .6))); s.oval(x, y, rr, rr, argb(a, mix(c, 0xFFFFFF, .5)), argb(a, c));
            double sp = s.now / 1.2e8 + i; s.arc(x + Math.cos(sp) * rr * .9, y + Math.sin(sp) * rr * .9, rr * .9, rr * .9, Math.max(.8, rr * .13), sp + Math.PI - .75, sp + Math.PI + .75, argb(a * .85, 0xFFFFFF));
            s.badge(n.kind(), x + rr, y - rr, rr * .5, a);
            if (!miss) s.shine(x, y, rr * 1.4, rr * 1.4, c, .6);
            if (!gone && !miss && d < .34 && d > -.05) { double k = Math.max(0, d) / .34; s.circle(cx + X, ny - .62 * up, r * (1.45 + 2.2 * k), 1.8, argb((1 - k) * .95, c)); }
        }
    }
    private void stadium(double half) {
        back(y0, hy, 0x0A1030, 0x24346A);
        for (int i = 0; i < 40; i++) { double x = x0 + noise(i, 1) * w, y = y0 + noise(i, 2) * h * .12; s.rect(x, y, x + 1, y + 1, argb(.5 + .4 * Math.sin(s.now / 5e8 + i), 0xFFFFFF)); }
        double u = h * .03;
        for (int k = 0; k < 5; k++) { // everybody's here
            double y = hy - h * .1 + k * u * 1.1;
            s.rect(x0, y - u * .5, x1, y + u * 1.2, 0xFF000000 | mix(0x1A2448, 0x2C3C6E, k / 5.0));
            for (int i = 0; i * u < w + u; i++) { long id = i + k * 1000L; double hop = noise(id, 5) < .55 ? Math.abs(Math.sin(beat * Math.PI + noise(id, 6))) * u * (.3 + (p.combo > 20 ? .4 : 0)) : 0, x = x0 + i * u + (k % 2) * u * .5; int c = new int[]{0xE8705A, 0xF2C14E, 0x5AB0E8, 0xE8E4F0, 0x7AD07A, 0xC07AE0}[(int) (noise(id, 4) * 6)]; s.rect(x - u * .3, y - u * .4 - hop, x + u * .3, y + u * .2 - hop, 0xFF000000 | mix(0xD8A080, 0x7A5038, noise(id, 7))); s.rect(x - u * .36, y + u * .2 - hop, x + u * .36, y + u, 0xFF000000 | mix(c, 0x1A2040, .25)); }
        }
        s.rect(x0, hy + h * .055, x1, hy + h * .1, 0xFF16224A);
        String[] ad = {"NOTE BLOCKS", "VEE & CO", "24/7 PIZZA", "TIN CAN RADIO"};
        for (int i = 0; i < 4; i++) s.text(ad[i], x0 + w * (i + .5) / 4, hy + h * .078, .9, argb(.6 + .3 * pulse, 0xBFD0FF));
        s.quad(x0, hy + h * .1, 0xFF1E6A4A, x1, hy + h * .1, 0xFF1E6A4A, x1, y1, 0xFF2A8A5A, x0, y1, 0xFF2A8A5A);
        double[] ds = {1, .75, .5, .25, 0};
        for (int i = 0; i < 4; i++) court(half, ds[i], ds[i + 1], i % 2 == 0 ? 0x2A5CB0 : 0x2F66C0);
        for (int k = -1; k <= 1; k += 2) { s.line(cx + k * half * near(1), gy(1), cx + k * half, gy(0), 2, 0xF0FFFFFF); s.line(cx + k * half * .78 * near(1), gy(1), cx + k * half * .78, gy(0), 1.6, 0xD0FFFFFF); }
        for (double d : new double[]{1, .74, .26, 0}) s.rect(cx - half * near(d), gy(d) - 1, cx + half * near(d), gy(d) + 1, 0xE0FFFFFF);
        s.line(cx, gy(.74), cx, gy(.26), 1.6, 0xD0FFFFFF);
        for (int k = -1; k <= 1; k += 2) s.shine(cx + k * w * .42, y0 + 4, h * .3, h * .2, 0xDCE8FF, .9 + pulse * .3);
    }
    private void court(double half, double a, double b, int c) { double sa = near(a), sb = near(b); s.quad(cx - half * sa, gy(a), cx + half * sa, gy(a), cx + half * sb, gy(b), cx - half * sb, gy(b), 0xFF000000 | c); }

    // ---------------------------------------------------------------- the climb

    void climb() {
        double line = y1 - h * .4, len = line - y0, cw = Math.min(h * .25, w * .72 / lanes), mid = (lanes - 1) / 2.0, half = cw * lanes / 2 + h * .06, size = h * .125, lw = cw * .82, lh = h * .036, fallen = t / show * len;
        double up = along();
        wall(half, fallen, up);
        int from = s.first(6000), to = s.last(show * 1.05);
        for (int i = to - 1; i >= from; i--) {
            Note n = s.notes.get(i);
            if (s.skip(i, n)) continue;
            double d = s.d(n), x = cx + (n.lane() - mid) * cw, y = line - len * d;
            boolean hold = p.run.holds(i), miss = p.run.missed(i), hit = s.hit(i);
            if (hold) y = line;
            else if (hit && n.length() > 0) y = line + (t - n.end()) / show * len;
            int c = miss ? 0x6A6670 : s.tone(n);
            if (n.length() > 0 && (!hit || hold)) { // a rope, up to where it ends
                double e = Math.max(y0 - 10, line - len * (n.end() - t) / show);
                if (e < y) { s.rect(x - 2.4, e, x + 2.4, y, argb(miss ? .4 : 1, 0x6A4A2A)); s.rect(x - 1.4, e, x + .8, y, argb(miss ? .4 : 1, mix(c, 0xE0B070, .5))); for (double k = e + ((fallen % 12) + 12) % 12; k < y; k += 12) s.rect(x - 4, k, x + 4, k + 2.4, argb(miss ? .4 : 1, c)); if (hold) s.shine(x, line, cw * .5, h * .06, c, 1.1); }
            }
            if (y > y1 + lh * 3 || y < y0 - lh * 3) continue;
            if (s.echo(i)) { s.box(x - lw / 2, y, x + lw / 2, y + lh, 1.6, argb(1, c)); continue; }
            if (n.kind().avoid()) { if (!hit) s.badge(n.kind(), x, y + lh * .4, lh * .95, miss ? .4 : 1); continue; }
            if (miss) { double a = Math.max(0, (t - n.time() - 165) / 1000); for (int k = 0; k < 4; k++) { double qx = x - lw / 2 + lw * (k + .5) / 4 + (noise(i, k) - .5) * a * 40, qy = y + a * a * h * (.6 + noise(i, k + 9)); s.rect(qx - lw / 9, qy, qx + lw / 9, qy + lh, argb(.8 - a, 0x5A5460)); } continue; }
            ledge(x, y, lw, lh, c, hit ? .75 : 1, i, up);
            if (!hit) {
                s.sign(x, y + lh * .55, lh * .5, dir(n.lane()), 0xFFFFFFFF);
                s.badge(n.kind(), x + lw * .42, y - lh * .5, lh * .5, 1);
                s.shine(x, y + lh / 2, lw * .5, lh, c, .55);
            } else if (t - n.time() < 260) { double k = 1 - (t - n.time()) / 260; for (int j = 0; j < 5; j++) s.rect(x + (noise(i, j) - .5) * lw * (1.6 - k), y + lh + (1 - k) * h * .1 * noise(i, j + 5), x + (noise(i, j) - .5) * lw * (1.6 - k) + 2, y + lh + (1 - k) * h * .1 * noise(i, j + 5) + 2, argb(k, 0xD8CDBB)); }
        }
        // the height to grab them at
        for (int l = 0; l < lanes; l++) {
            double x = cx + (l - mid) * cw, a = s.age(l);
            boolean on = s.pressed(l);
            int c = s.color(l);
            double e = lw / 2 + 4;
            for (int k = -1; k <= 1; k += 2) { s.rect(x + k * e - 1.2, line - 4, x + k * e + 1.2, line + lh + 4, argb(1, on ? 0xFFFFFF : c)); s.rect(Math.min(x + k * e, x + k * (e - 7)), line - 4, Math.max(x + k * e, x + k * (e - 7)), line - 2, argb(1, on ? 0xFFFFFF : c)); s.rect(Math.min(x + k * e, x + k * (e - 7)), line + lh + 2, Math.max(x + k * e, x + k * (e - 7)), line + lh + 4, argb(1, on ? 0xFFFFFF : c)); }
            if (on) s.rect(x - e, line - 4, x + e, line + lh + 4, argb(.18, c));
            if (a < .2) s.shine(x, line + lh / 2, lw * .8, h * .08, c, (1 - a / .2) * 1.6);
            s.spark(l, x, line, lh * 1.4);
        }
        climber(line, len, cw, mid, size, lh);
        if (s.keys) for (int l = 0; l < lanes; l++) s.label(l, cx + (l - mid) * cw, line + lh + 14, 1.2);
        // how high
        double mx = x1 - h * .1, ma = y0 + h * .2, mb = y1 - h * .24;
        s.rect(mx - 2.5, ma, mx + 2.5, mb, 0xC0100E1C); s.rect(mx - 1.5, mb - (mb - ma) * up, mx + 1.5, mb, 0xFFFFD34A);
        s.tri(mx - 9, mb - (mb - ma) * up - 5, mx - 9, mb - (mb - ma) * up + 5, mx - 3, mb - (mb - ma) * up, 0xFFFFFFFF);
        s.tri(mx, ma - 14, mx + 9, ma - 10, mx, ma - 6, 0xFFE8433F); s.rect(mx - .8, ma - 14, mx + .8, ma, 0xFFF0F0F0);
        s.text((int) Math.max(0, up * (end() / 1000) * 5) + " m", mx - 2, mb + 9, 1, 0xFFFFFFFF);
        s.edges = new double[][]{{cx - half, y0, cx - half, y1}, {cx + half, y0, cx + half, y1}};
        s.said(cx, y0 + h * .3, 1.5);
        if (mine) s.meter(x1 - 28, y1 - 40);
    }
    /** They hang on the last one while it goes down, and jump for the next. */
    private void climber(double line, double len, double cw, double mid, double size, double lh) {
        int b = s.first(0);
        while (b < s.notes.size() && (s.notes.get(b).time() <= t || s.notes.get(b).kind().avoid())) b++;
        int a = b - 1;
        while (a >= 0 && s.notes.get(a).kind().avoid()) a--;
        double from = a < 0 ? 0 : s.notes.get(a).lane() - mid, e = a < 0 ? -1e9 : s.notes.get(a).end(), hang = Math.max(0, Math.min(h * .13, (t - e) / show * len)), x = from, y = hang, jump = 0;
        if (b < s.notes.size()) {
            double tb = s.notes.get(b).time(), J = Math.min(260, Math.max(60, (tb - e) * .75)), f = Math.max(0, Math.min(1, (t - tb + J) / J)), q = ease(f);
            x = from + (s.notes.get(b).lane() - mid - from) * q; y = hang * (1 - q) - Math.sin(f * Math.PI) * h * .035; jump = f > 0 && f < 1 ? Math.sin(f * Math.PI) : 0;
        }
        boolean hold = a >= 0 && t < e && p.run.holds(a), done = b >= s.notes.size() && t > e + 700;
        double hu = hurt(p), shake = hu < .4 ? Math.sin(hu * 60) * (1 - hu / .4) * h * .012 : 0;
        Puppet m = new Puppet();
        double reach = hold ? Math.sin(t / 90) * .45 : 0;
        m.rightArm = (float) (-2.95 + Math.max(0, reach) + jump * .7); m.leftArm = (float) (-2.95 + Math.max(0, -reach) - jump * .15); m.rightArmZ = -.12f; m.leftArmZ = .12f;
        double kick = Math.sin(beat * Math.PI * 2) * .15;
        m.rightLeg = (float) (-.35 + kick - jump * .9 + reach); m.leftLeg = (float) (-.2 - kick + jump * .7 - reach); m.headX = -.45f;
        m.tip = Math.sin(beat * Math.PI) * 3 + (b < s.notes.size() ? jump * 12 * Math.signum(s.notes.get(b).lane() - mid - from) : 0);
        if (hu < .4) m.green = m.blue = .5f;
        double px = cx + x * cw + shake, py = line + y + size * 1.96;
        if (done) { m.rightArm = m.leftArm = -2.8f; m.rightArmZ = -.4f; m.leftArmZ = .4f; m.rightLeg = m.leftLeg = 0; m.headX = 0; m.tip = 0; py = line + size * 1.9 - Math.abs(Math.sin(beat * Math.PI)) * size * .4; ledge(px, line + size * 1.9, cw * 1.3, lh * 1.4, 0xFFD34A, 1, 7, 1); }
        m.draw(g, me, px, py, size, done ? 0 : 180);
    }
    private void ledge(double x, double y, double lw, double lh, int c, double k, long id, double up) {
        int rock = up < .3 ? 0x7A6A5A : up < .6 ? 0x8A8C98 : up < .85 ? 0x9AC4E0 : 0x6A5AA0, grass = up < .3 ? 0x6CB84A : up < .6 ? 0xB8BAC6 : up < .85 ? 0xF4FAFF : 0xC8A0FF;
        s.rect(x - lw / 2 - 1, y - 1, x + lw / 2 + 1, y + lh + 1, argb(k, 0x14101C));
        s.rect(x - lw / 2, y, x + lw / 2, y + lh, argb(k, mix(rock, c, .55)));
        s.rect(x - lw / 2, y, x + lw / 2, y + lh * .28, argb(k, mix(grass, c, .25)));
        s.rect(x - lw / 2, y + lh * .8, x + lw / 2, y + lh, argb(k * .4, 0));
        for (int i = 0; i < 3; i++) { double q = x - lw / 2 + lw * (.15 + .7 * noise(id, i)); s.rect(q, y + lh * .28, q + lw * .05, y + lh * (.4 + .2 * noise(id, i + 4)), argb(k, mix(grass, c, .25))); }
    }
    /** From a cave up into the stars, depending on how far the song is. */
    private void wall(double half, double fallen, double up) {
        int[] top = {0x3A7AC0, 0x5A8AD8, 0x2A3A8A, 0x05030F}, low = {0xA8D8F0, 0xFFD0B0, 0x9A6AC0, 0x2A1450}, brick = {0x5E5046, 0x6E707E, 0x7AA6C8, 0x3A2E66};
        double q = up * 3; int a = Math.min(2, (int) q); double f = ease((q - a - .6) / .4);
        back(y0, y1, mix(top[a], top[a + 1], f), mix(low[a], low[a + 1], f));
        if (up > .55) for (int i = 0; i < 80; i++) { double x = x0 + noise(i, 1) * w, y = y0 + ((noise(i, 2) * h + fallen * .06) % h + h) % h; s.rect(x, y, x + 1.2, y + 1.2, argb((up - .55) * 2.4 * (.5 + .5 * noise(i, 3)), 0xFFFFFF)); }
        for (int i = 0; i < 9; i++) { double span = h * 1.5, y = y0 - h * .25 + ((noise(i, 5) * span + fallen * .22) % span + span) % span, x = x0 + noise(i, 6) * w, r = h * (.06 + .06 * noise(i, 7)); int c = argb(up > .8 ? .15 : .75, 0xFFFFFF); s.rect(x - r * 1.6, y - r * .3, x + r * 1.6, y + r * .3, c); s.rect(x - r * .8, y - r * .7, x + r * .7, y - r * .3, c); }
        int b = mix(brick[a], brick[a + 1], f);
        s.rect(cx - half - 5, y0, cx + half + 5, y1, 0xFF000000 | mix(b, 0, .55));
        double bh = h * .06, off = (fallen % (bh * 2) + bh * 2) % (bh * 2); long k = (long) Math.floor(fallen / (bh * 2)) * 2;
        for (int j = -2; j * bh < h + bh; j++) {
            double y = y0 + j * bh + off, bw = half * 2 / 7; long id = j - k; boolean odd = Math.floorMod(id, 2) == 1;
            for (int i = odd ? -1 : 0; i < 7; i++) { double x = cx - half + (i + (odd ? .5 : 0)) * bw, l = Math.max(cx - half, x + .8), e = Math.min(cx + half, x + bw - .8); if (e > l) { double n = noise(id * 31 + i, 8); s.rect(l, y + .8, e, y + bh - .8, 0xFF000000 | mix(b, n < .5 ? 0 : 0xFFFFFF, Math.abs(n - .5) * .22)); s.rect(l, y + .8, e, y + 2, argb(.12, 0xFFFFFF)); if (noise(id * 31 + i, 9) < .03) s.rect(l + (e - l) * .42, y + bh * .25, l + (e - l) * .58, y + bh * .75, argb(.6, mix(0xFFC46A, 0xFFF0B0, pulse))); } }
        }
        if (Config.now.cover > .3) s.rect(cx - half, y0, cx + half, y1, argb((Config.now.cover - .3) * .5, 0x050409));
    }
}
