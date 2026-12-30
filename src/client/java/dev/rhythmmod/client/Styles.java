package dev.rhythmmod.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Song;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/** The different kinds of rhythm game a song can be played as. The notes and keys are the same in all of them. */
final class Styles {
    enum Style {
        CLASSIC("classic", "Arrows", "Arrows glide to the ones standing still, like Friday Night Funkin'", false, "SICK!", "GOOD", "OK", "BAD", "MISS"),
        STAGE("stage", "Main Stage", "A neon road coming at you with glowing bars, like Fortnite Festival", false, "PERFECT", "GREAT", "GOOD", "ALMOST", "MISSED"),
        ROCK("rock", "Rock Neck", "Round gems on a guitar neck, flames when you hit, like Guitar Hero and Clone Hero", false, "ROCKING", "GREAT", "GOOD", "SLOPPY", "MISS"),
        DANCE("dance", "Dance Pad", "Arrows coloured by where they are in the beat, like DDR and StepMania", false, "FANTASTIC", "EXCELLENT", "GREAT", "DECENT", "MISS"),
        CIRCLES("circles", "Circles", "Circles all over the screen: hit them when the ring closes, like osu!", false, "300", "200", "100", "50", "X"),
        DRUM("drum", "Festival Drum", "Notes roll in from the side to the drum. Red with the inside keys, blue with the outside ones, like Taiko", true, "GOOD!", "GOOD", "OK", "OK", "BAD"),
        RING("ring", "Ring", "Notes fly out from the middle to a ring of buttons, like maimai", false, "CRITICAL", "PERFECT", "GREAT", "GOOD", "MISS"),
        BLOCKS("blocks", "Block Slicer", "Blocks fly at you and split in two, like Beat Saber", false, "115", "100", "80", "50", "MISS"),
        TARGETS("targets", "Targets", "Symbols fly onto their targets from every side, like Project DIVA", false, "COOL", "FINE", "SAFE", "SAD", "WORST"),
        RUNNER("runner", "Runner", "Slimes run at you high and low. Left keys for the ground, right keys for the air, like Muse Dash", true, "PERFECT", "GREAT", "GREAT", "PASS", "MISS"),
        KEYS("keys", "Key Machine", "Slim bars dropping onto a keyboard with light beams, like beatmania and DJMAX", false, "JUST", "GREAT", "GOOD", "BAD", "POOR"),
        TILES("tiles", "Piano Tiles", "Black tiles on white: don't miss one", false, "PERFECT", "GREAT", "GOOD", "OK", "MISS"),
        SHEET("sheet", "Sheet Music", "The notes on a stave, reading from right to left", true, "BRAVO", "GOOD", "FAIR", "ROUGH", "MISSED"),
        ORBIT("orbit", "Orbit", "Two planets dance along a path made of the song's rhythm. One key is all you need, like A Dance of Fire and Ice", false, "PERFECT", "GREAT", "EARLY/LATE", "BARELY", "MISSED"),
        LIVE("live", "Live Band", "Two buttons, and your bandmates play their own lanes beside you, like Lightners Live from Deltarune", false, "GOLD!", "GREAT", "GOOD", "OK", "MISS"),
        RAILS("rails", "Rail Shooter", "You ride along, aim, and shoot the lamps on the beat. With the mouse, a Wii Remote you point, or a stick, like Rez and House of the Dead", false, "BULLSEYE", "GREAT", "GOOD", "CLOSE", "MISSED"),
        FIGHT("fight", "Showdown", "One on one: stop every hit before it gets to you, and hit back. High, low and in between, like an old fighting game", false, "CRITICAL!", "COUNTER", "BLOCKED", "GRAZED", "OOF"),
        RALLY("rally", "Rally", "Tennis at night: run to where the ball comes down and send it back over the net", false, "ACE!", "SMASH", "GOOD", "FRAME", "OUT"),
        CLIMB("climb", "Climb", "Jump from ledge to ledge, from the ground up to the stars. Grab each one when it gets to your hands", false, "SOLID!", "GOOD GRIP", "GOT IT", "SLIPPING", "MISSED");
        final String id, name, tip;
        /** goes across the whole screen */
        final boolean strip;
        final String[] words;
        Style(String id, String name, String tip, boolean strip, String... words) { this.id = id; this.name = name; this.tip = tip; this.strip = strip; this.words = words; }
        /** Two kinds of notes instead of a key for each: any key of the kind will do. */
        /** takes the whole screen, with a picture of its own behind it */
        boolean full() { return this == FIGHT || this == RALLY || this == CLIMB; }
        boolean pairs() { return this == DRUM || this == RUNNER || this == ORBIT; }
    }
    static Style of(String id) { for (Style s : Style.values()) if (s.id.equals(id)) return s; return Style.CLASSIC; }
    static Style now() { if (Tutorial.on()) return Style.CLASSIC; if (Session.scene != null || Session.song != null && Session.song.scene && Config.now.scene > 0) return Style.ORBIT; if (Session.song != null && !Session.styled.isEmpty()) return of(Session.styled); for (Style s : Style.values()) if (s.id.equals(Config.now.style)) return s; return Style.CLASSIC; }
    /** Which kind a lane is in a style with two: 0 = inside / ground, 1 = outside / air. */
    static int kind(Style s, int lane, int lanes) { return s == Style.ORBIT ? 0 : lanes == 2 ? lane : s == Style.RUNNER ? lane * 2 >= lanes ? 1 : 0 : lane < Math.max(1, lanes / 4) || lane >= lanes - Math.max(1, lanes / 4) ? 1 : 0; }

    // ---------------------------------------------------------------- drawing

    final GuiGraphics g;
    final Style style;
    final Session.Player p;
    final Song song;
    final double t, show, x0, y0, x1, y1;
    final boolean mine, keys, boost;
    final int lanes;
    final long now = System.nanoTime();
    final double beat;
    final List<Note> notes;

    /** Draws somebody's notes into a box on the screen. speed = how much faster than normal */
    static void draw(GuiGraphics g, Style s, Session.Player p, Song song, double time, double speed, double rate, double x0, double y0, double x1, double y1, boolean mine) { new Styles(g, s, p, song, time, speed, rate, x0, y0, x1, y1, mine).draw(); }
    private Styles(GuiGraphics g, Style s, Session.Player p, Song song, double time, double speed, double rate, double x0, double y0, double x1, double y1, boolean mine) {
        this.g = g; style = s; this.p = p; this.song = song; t = time; this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1; this.mine = mine;
        show = 1700 / speed * rate;
        lanes = p.part.lanes;
        keys = mine && time < 6000;
        boost = p.run.boosting(time);
        notes = p.run.notes;
        beat = song.beatAt(time);
    }
    /** Just the shapes, for others to draw with. */
    static Styles pen(GuiGraphics g) { return new Styles(g); }
    private Styles(GuiGraphics g) { this.g = g; style = null; p = null; song = null; notes = null; t = show = x0 = y0 = x1 = y1 = beat = 0; mine = keys = boost = false; lanes = 0; }

    /** soft light round things, all put on at once at the end: x, y, radius, radius, colour, strength */
    private final List<double[]> shine = new java.util.ArrayList<>();
    void shine(double x, double y, double rx, double ry, int c, double a) { shine.add(new double[]{x, y, rx * 1.6, ry * 1.6, c, a * .34}); if (boost ) shine.add(new double[]{x, y, rx * 2.1, ry * 2.1, Overdrive.GOLD, a * .5}); }
    /** the edges of the board, for Overdrive's lightning */
    double[][] edges = {};
    /** Sparks when a lane was hit just now. */
    void spark(int lane, double x, double y, double size) { if (p.burst == null || p.burst.length != p.lit.length) p.burst = p.lit.clone(); if (p.burst[lane] == p.lit[lane]) return; p.burst[lane] = p.lit[lane]; Glow.burst(p.sparks, x, y, color(lane), size, boost); }
    private void finish() {
        if (!shine.isEmpty()) { Glow.begin(g); for (double[] s : shine) Glow.spot(s[0], s[1], s[2], s[3], (int) s[4], s[5]); Glow.end(); }
        if (boost && edges.length > 0) Overdrive.edge(g, edges, beat);
        Glow.sparks(g, p.sparks);
    }

    /** What a note looks like it's made of. */
    int tone(Note n) { return tone(n, color(n.lane())); }
    static int tone(Note n, int c) { return switch (n.kind()) { case MINE -> 0x5A1420; case DEATH -> 0x1A1420; case HEAL -> 0x3BD66B; case GOLD -> 0xFFC93A; case MUST -> 0xFFE23A; default -> c; }; }
    /** 1 = there, 0 = not to be seen: ghost notes, and the Hidden and Sudden twists */
    static double seen(Session.Player p, Note n, double q) {
        double a = 1;
        if (n.kind() == Kind.GHOST) a = Math.min(a, (q - .42) / .16);
        if (p.twists.contains("hidden")) a = Math.min(a, (q - .3) / .18);
        if (p.twists.contains("sudden")) a = Math.min(a, (.48 - q) / .12);
        return Math.max(0, Math.min(1, a)) * Math.max(.001, 1 - p.veil);
    }
/** can't draw a note half there; when they have to be played from memory these show them for a moment, far away */
    private boolean solid() { return !(style == Style.STAGE || style == Style.ROCK || style == Style.BLOCKS); }
    boolean skip(int i, Note n) { return p.run.passed(i) || p.run.waiting(i) && (solid() ? p.veil > 0 && d(n) < p.veil * .6 : false) || p.run.waiting(i) && seen(p, n, d(n)) / (solid() ? Math.max(.001, 1 - p.veil) : 1) < (style == Style.STAGE || style == Style.ROCK || style == Style.BLOCKS ? .02 : .5); }
    /** Boomerang notes nearly arrive, turn round, and come back. */
    static double bend(double q) { return q > .5 ? .3 + (q - .5) * 1.4 : q > .3 ? .3 + (.5 - q) * 2.25 : q > 0 ? q * 2.5 : q; }

    /** The other half of a pair, when one key is enough. */
    boolean echo(int i) { return p.run.echo(i) && p.run.waiting(i); }
    void box(double ax, double ay, double bx, double by, double w, int c) { rect(ax, ay, bx, ay + w, c); rect(ax, by - w, bx, by, c); rect(ax, ay + w, ax + w, by - w, c); rect(bx - w, ay + w, bx, by - w, c); }

    /** The sign on a special note. */
    void badge(Kind k, double x, double y, double r, double a) {
        if (k == Kind.NORMAL || k == Kind.QUIET || a <= .03) return;
        double w = System.nanoTime() / 1e9;
        switch (k) {
            case MINE, DEATH -> {
                boolean dead = k == Kind.DEATH;
                int c = dead ? 0x2A2233 : 0x3A0E18, e = dead ? 0xB46BFF : 0xFF3B4E;
                for (int i = 0; i < 8; i++) { double n = i * Math.PI / 4 + w * 1.4, m = .24; tri(x + Math.cos(n) * r * 1.5, y + Math.sin(n) * r * 1.5, x + Math.cos(n + m) * r * .85, y + Math.sin(n + m) * r * .85, x + Math.cos(n - m) * r * .85, y + Math.sin(n - m) * r * .85, argb(a, e)); }
                oval(x, y, r, r, argb(a, c)); circle(x, y, r * .95, Math.max(1, r * .16), argb(a, e));
                if (dead) { oval(x, y - r * .1, r * .55, r * .5, argb(a, 0xF2ECFF)); rect(x - r * .3, y + r * .2, x + r * .3, y + r * .55, argb(a, 0xF2ECFF)); for (int s = -1; s <= 1; s += 2) oval(x + s * r * .22, y - r * .08, r * .15, r * .17, argb(a, 0x1A1024)); }
                else { double f = .6 + .4 * Math.sin(w * 9); line(x - r * .4, y - r * .4, x + r * .4, y + r * .4, r * .26, argb(a * f, 0xFFD0D0)); line(x + r * .4, y - r * .4, x - r * .4, y + r * .4, r * .26, argb(a * f, 0xFFD0D0)); }
            }
            case HEAL -> { oval(x, y, r, r, argb(a, 0xF2FFF4)); rect(x - r * .22, y - r * .65, x + r * .22, y + r * .65, argb(a, 0x25B455)); rect(x - r * .65, y - r * .22, x + r * .65, y + r * .22, argb(a, 0x25B455)); }
            case GOLD -> { oval(x, y, r, r, argb(a, 0xA86A00)); oval(x, y, r * .86, r * .86, argb(a, 0xFFE27A), argb(a, 0xFFB52A)); for (int i = 0; i < 5; i++) { double n = -Math.PI / 2 + i * Math.PI * .4, m = .62; tri(x + Math.cos(n) * r * .72, y + Math.sin(n) * r * .72, x + Math.cos(n + m) * r * .3, y + Math.sin(n + m) * r * .3, x + Math.cos(n - m) * r * .3, y + Math.sin(n - m) * r * .3, argb(a, 0xFFFFFF)); } oval(x, y, r * .33, r * .33, argb(a, 0xFFFFFF)); }
            case MUST -> { double z = r * (1.1 + .12 * Math.sin(w * 10)); tri(x, y - z * 1.1, x + z * 1.1, y + z * .8, x - z * 1.1, y + z * .8, argb(a, 0x241C00)); tri(x, y - z * .85, x + z * .85, y + z * .65, x - z * .85, y + z * .65, argb(a, 0xFFE23A)); rect(x - r * .13, y - r * .4, x + r * .13, y + r * .25, argb(a, 0x241C00)); rect(x - r * .13, y + r * .36, x + r * .13, y + r * .58, argb(a, 0x241C00)); }
            case BACK -> { oval(x, y, r, r, argb(a, 0x1B1236)); arc(x, y, r * .55, r * .55, r * .24, -2.4, 1.9, argb(a, 0xC9A2FF)); double n = 1.9; tri(x + Math.cos(n) * r * .55 - r * .5, y + Math.sin(n) * r * .55 + r * .02, x + Math.cos(n) * r * .55 + r * .12, y + Math.sin(n) * r * .55 - r * .36, x + Math.cos(n) * r * .55 + r * .12, y + Math.sin(n) * r * .55 + r * .38, argb(a, 0xC9A2FF)); }
            case GHOST -> { oval(x, y - r * .1, r * .72, r * .75, argb(a * .85, 0xEFF6FF)); rect(x - r * .72, y - r * .1, x + r * .72, y + r * .6, argb(a * .85, 0xEFF6FF)); for (int s = -1; s <= 1; s++) oval(x + s * r * .48, y + r * .6, r * .24, r * .22, argb(a * .85, 0xEFF6FF)); for (int s = -1; s <= 1; s += 2) oval(x + s * r * .26, y - r * .1, r * .13, r * .2, argb(a, 0x232038)); }
            case SWAP -> { oval(x, y, r, r, argb(a, 0x10263A)); for (int s = -1; s <= 1; s += 2) { double yy = y + s * r * .3; line(x - r * .5, yy, x + r * .5, yy, r * .2, argb(a, 0x7FE4FF)); tri(x + s * r * .8, yy, x + s * r * .35, yy - r * .3, x + s * r * .35, yy + r * .3, argb(a, 0x7FE4FF)); } }
            case ALT -> { for (int i = 0; i < 4; i++) { double n = i * Math.PI / 2 + w; tri(x + Math.cos(n) * r * .75, y + Math.sin(n) * r * .75, x + Math.cos(n + .8) * r * .2, y + Math.sin(n + .8) * r * .2, x + Math.cos(n - .8) * r * .2, y + Math.sin(n - .8) * r * .2, argb(a, 0xFFFFFF)); } }
            default -> { }
        }
    }

    private void draw() {
        switch (style) {
            case STAGE, ROCK -> road();
            case BLOCKS -> blocks();
            case KEYS, TILES -> columns();
            case DRUM -> drum();
            case RUNNER -> runner();
            case SHEET -> sheet();
            case CIRCLES, TARGETS -> places();
            case RING -> ring();
            case ORBIT -> orbit();
            case LIVE -> live();
            case FIGHT -> new Arcade(this).fight();
            case RALLY -> new Arcade(this).rally();
            case CLIMB -> new Arcade(this).climb();
            case RAILS -> { if (p == Session.me) Session.ahead = show; new Ride(g, p, song, t, show, x0, y0, x1, y1, mine).draw(); }
            default -> { }
        }
        finish();
        g.flush();
    }

    private static int argb(double a, int rgb) { return (int) (Math.max(0, Math.min(1, a)) * 255) << 24 | rgb & 0xFFFFFF; }
    private static int mix(int a, int b, double f) { int o = 0; for (int s = 0; s < 24; s += 8) o |= (int) ((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * f) << s; return o; }
    int color(int lane) { return Highway.color(lane, lanes); }
    double pulse() { return Math.exp(-(beat - Math.floor(beat)) * 5); }
    /** seconds since a lane was last hit */
    double age(int lane) { return p.lit[lane] == 0 ? 99 : (now - p.lit[lane]) / 1e9; }
    boolean pressed(int lane) { return p.me ? p.down[lane] != 0 : p.run.held(lane); }
    boolean hit(int i) { return !p.run.waiting(i) && !p.run.missed(i) && !p.run.passed(i); }

    void quad(double ax, double ay, int ac, double bx, double by, int bc, double cx, double cy, int cc, double dx, double dy, int dc) {
        double area = (bx - ax) * (cy - ay) - (cx - ax) * (by - ay) + (cx - ax) * (dy - ay) - (dx - ax) * (cy - ay);
        VertexConsumer b = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        // the game only draws quads that go round one way
        if (area < 0) { b.addVertex(m, (float) ax, (float) ay, 0).setColor(ac); b.addVertex(m, (float) bx, (float) by, 0).setColor(bc); b.addVertex(m, (float) cx, (float) cy, 0).setColor(cc); b.addVertex(m, (float) dx, (float) dy, 0).setColor(dc); }
        else { b.addVertex(m, (float) dx, (float) dy, 0).setColor(dc); b.addVertex(m, (float) cx, (float) cy, 0).setColor(cc); b.addVertex(m, (float) bx, (float) by, 0).setColor(bc); b.addVertex(m, (float) ax, (float) ay, 0).setColor(ac); }
    }
    void quad(double ax, double ay, double bx, double by, double cx, double cy, double dx, double dy, int c) { quad(ax, ay, c, bx, by, c, cx, cy, c, dx, dy, c); }
    void rect(double ax, double ay, double bx, double by, int c) { quad(ax, ay, bx, ay, bx, by, ax, by, c); }
    void tri(double ax, double ay, double bx, double by, double cx, double cy, int c) { quad(ax, ay, bx, by, cx, cy, cx, cy, c); }
    void line(double ax, double ay, double bx, double by, double w, int c) { double l = Math.max(1e-6, Math.hypot(bx - ax, by - ay)), nx = (ay - by) / l * w / 2, ny = (bx - ax) / l * w / 2; quad(ax + nx, ay + ny, bx + nx, by + ny, bx - nx, by - ny, ax - nx, ay - ny, c); }
    void oval(double x, double y, double rx, double ry, int c) { oval(x, y, rx, ry, c, c); }
    void oval(double x, double y, double rx, double ry, int in, int out) {
        int n = rx > 30 ? 40 : 20;
        for (int i = 0; i < n; i += 2) {
            double a = i * 2 * Math.PI / n, b = (i + 1) * 2 * Math.PI / n, c = (i + 2) * 2 * Math.PI / n;
            quad(x, y, in, x + Math.cos(a) * rx, y + Math.sin(a) * ry, out, x + Math.cos(b) * rx, y + Math.sin(b) * ry, out, x + Math.cos(c) * rx, y + Math.sin(c) * ry, out);
        }
    }
    void arc(double x, double y, double rx, double ry, double w, double from, double to, int c) {
        int n = Math.max(2, (int) (Math.abs(to - from) * (rx > 30 ? 8 : 4)));
        for (int i = 0; i < n; i++) {
            double a = from + (to - from) * i / n, b = from + (to - from) * (i + 1) / n, k = w / 2;
            quad(x + Math.cos(a) * (rx + k), y + Math.sin(a) * (ry + k), x + Math.cos(b) * (rx + k), y + Math.sin(b) * (ry + k), x + Math.cos(b) * (rx - k), y + Math.sin(b) * (ry - k), x + Math.cos(a) * (rx - k), y + Math.sin(a) * (ry - k), c);
        }
    }
    void circle(double x, double y, double r, double w, int c) { arc(x, y, r, r, w, 0, Math.PI * 2, c); }
    void text(String s, double x, double y, double size, int c) { if ((c >>> 24) < 8) return; Highway.text(g, s, x, y, size, c); }

    /** The first note that could still be on screen, and the first one that isn't yet. */
    int first(double back) { int a = 0, b = notes.size(); double at = t - back; while (a < b) { int m = (a + b) >>> 1; if (notes.get(m).time() < at) a = m + 1; else b = m; } return a; }
    int last(double ahead) { return first(-ahead); }
    double d(Note n) { return far(n, t, show); }
    static double far(Note n, double t, double show) { double q = (n.time() - t) / show; return n.kind() == Kind.BACK && n.length() <= 0 ? bend(q) : q; }

    /** What the last hit was worth, and how many in a row. */
    void said(double x, double y, double size) {
        if (p.said != null && now - p.saidAt < 550_000_000L) {
            double a = (now - p.saidAt) / 1e9, pop = 1 + .3 * Math.max(0, 1 - a * 9);
            int c = switch (p.said) { case SICK -> style == Style.STAGE ? 0xFFE66B : Highway.CYAN; case GOOD -> Highway.LIME; case OK -> Highway.GOLD; case BAD -> 0xFF9A4A; default -> Highway.RED; };
            Overdrive.big(g, p.ouchAt != 0 && now - p.ouchAt < 550_000_000L ? "OUCH!" : style.words[p.said.ordinal()], x, y, size * pop, argb((.55 - a) / .2, mix(c, 0xFFFFFF, .25)), mix(c, 0, .82));
        }
        if (p.combo >= 5) Overdrive.big(g, String.valueOf(p.combo), x, y + 11.5 * size, size * (.95 + .12 * pulse()), boost ? 0xFFFFE08A : 0xFFFFFFFF, 0x12101E);
    }
    void label(int lane, double x, double y, double size) { text(Tutorial.key(lane, lanes), x, y, size, 0xFFFFFFFF); }

    // ---------------------------------------------------------------- roads that come at you: Main Stage, Rock Neck

    private double cx, w, near, far;
    private static final double DEEP = 4.6;
    private static double z(double d) { return 1 + DEEP * Math.max(-.16, d); }
    private double py(double d) { return far + (near - far) / z(d); }
    private double px(double u, double d) { return cx + (u - lanes / 2.0) * w / z(d); }
    /** A piece of the road between two lanes' edges and two distances. */
    private void patch(double u0, double u1, double d0, double d1, int c0, int c1) { quad(px(u0, d0), py(d0), c0, px(u1, d0), py(d0), c0, px(u1, d1), py(d1), c1, px(u0, d1), py(d1), c1); }
    private static double fade(double d) { return Math.max(0, Math.min(1, (1.02 - d) / .22)); }

    private void road() {
        boolean rock = style == Style.ROCK;
        cx = (x0 + x1) / 2;
        w = Math.min((x1 - x0) / (lanes + .5), (y1 - y0) * .165);
        near = y1 - (y1 - y0) * .13;
        far = y0 + (y1 - y0) * .16;
        double cover = .45 + Config.now.cover * .5;
        int base = rock ? 0x1C1210 : 0x120F2C, edge = rock ? 0xC9B8A0 : 0x6A5BFF;
        for (int i = 9; i >= 0; i--) { double a = i / 10.0, b = (i + 1) / 10.0; patch(0, lanes, a == 0 ? -.13 : a, b, argb(cover * fade(a), base), argb(cover * fade(b), base)); }
        if (!rock) for (int l = 0; l < lanes; l++) { // a glow on every lane, brighter while you press it
            double k = pressed(l) ? .42 : .1 + pulse() * .05;
            patch(l + .03, l + .97, 0, .5, argb(k, color(l)), argb(0, color(l)));
        }
        double b0 = Math.ceil(beat - .5);
        for (int i = 0; i < 40; i++) { // lines on the beat
            double ms = (b0 + i - beat) * 60000 / song.bpmAt(t), q = ms / show;
            if (q > 1) break;
            boolean bar = Math.floorMod((long) (b0 + i), 4) == 0;
            double th = bar ? .012 : .006;
            patch(0, lanes, q, q + th, argb((bar ? .5 : .2) * fade(q), rock ? 0xD8D0C0 : 0xB8B0FF), argb((bar ? .5 : .2) * fade(q), rock ? 0xD8D0C0 : 0xB8B0FF));
        }
        for (int l = 0; l <= lanes; l++) { // between the lanes, or the strings
            boolean side = l == 0 || l == lanes;
            double u = rock && !side ? l - .5 : l, th = side ? .045 : .014;
            for (int i = 0; i < 4; i++) { double a = i == 0 ? -.13 : i / 4.0, b = (i + 1) / 4.0; int c = side ? edge : rock ? 0xAFA79A : 0x5A52A0; double k = side ? .95 : .6; patch(u - th, u + th, a, b, argb(k * fade(a), c), argb(k * fade(b), c)); }
            if (rock && l == lanes) { u = lanes - .5; patch(u - .014, u + .014, 0, 1, argb(.6, 0xAFA79A), argb(0, 0xAFA79A)); }
        }
        if (boost) { // chevrons racing towards you
            Glow.begin(g);
            for (int i = 0; i < 7; i++) {
                double q = ((i - beat * 1.4) % 7 + 7) % 7 / 7, k = fade(q) * .5, th = .035;
                for (int h = 0; h < 2; h++) { double a = h == 0 ? 0 : lanes, m = lanes / 2.0; Glow.quad(px(a, q), py(q), 0, px(m, q - .06), py(q - .06), k, px(m, q - .06 + th), py(q - .06 + th), k * .4, px(a, q + th), py(q + th), 0, i % 2 == 0 ? Overdrive.GOLD : Overdrive.HOT); }
            }
            Glow.end();
        }
        edges = new double[][]{{px(0, -.1), py(-.1), px(0, .9), py(.9)}, {px(lanes, -.1), py(-.1), px(lanes, .9), py(.9)}};
        // the pads
        for (int l = 0; l < lanes; l++) {
            boolean on = pressed(l);
            double x = px(l + .5, 0), y = near, r = w * .44;
            if (rock) {
                oval(x, y, r, r * .5, 0xFF15110F); arc(x, y, r * .88, r * .42, r * .2, 0, Math.PI * 2, argb(1, color(l)));
                oval(x, y - (on ? 0 : r * .12), r * .5, r * .26, argb(1, on ? color(l) : 0x55504A));
            } else {
                patch(l + .07, l + .93, -.012, .012, argb(on ? .9 : .28, color(l)), argb(on ? .9 : .28, color(l)));
                for (double[] q : new double[][]{{-.016, -.011}, {.011, .015}}) patch(l + .05, l + .95, q[0], q[1], argb(1, mix(color(l), 0xFFFFFF, .45)), argb(1, mix(color(l), 0xFFFFFF, .45)));
            }
        }
        int from = first(12000), to = last(show * 1.02);
        for (int i = to - 1; i >= from; i--) { // tails
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            if (n.length() <= 0 || hit(i) && !p.run.holds(i)) continue;
            double s = p.run.holds(i) ? 0 : Math.max(-.13, d(n)), e = Math.min(1, (n.end() - t) / show);
            if (e <= s) continue;
            int c = p.run.missed(i) ? 0x55525F : tone(n);
            double half = rock ? .09 : .2, glow = p.run.holds(i) ? .95 : .7;
            if (echo(i)) { for (int k = 0; k < 5; k++) { double a = s + (e - s) * k / 5, b = s + (e - s) * (k + 1) / 5; for (int h = -1; h <= 1; h += 2) patch(n.lane() + .5 + h * half - .02, n.lane() + .5 + h * half + .02, a, b, argb(.8 * fade(a), c), argb(.8 * fade(b), c)); } continue; }
            for (int k = 0; k < 5; k++) { double a = s + (e - s) * k / 5, b = s + (e - s) * (k + 1) / 5; patch(n.lane() + .5 - half, n.lane() + .5 + half, a, b, argb(glow * fade(a), c), argb(glow * fade(b), c)); patch(n.lane() + .5 - half * .3, n.lane() + .5 + half * .3, a, b, argb(.55 * fade(a), 0xFFFFFF), argb(.55 * fade(b), 0xFFFFFF)); }
        }
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            double q = d(n);
            if (q < -.15 || hit(i)) continue;
            boolean miss = p.run.missed(i);
            int c = miss ? 0x55525F : tone(n);
            double k = fade(q) * (miss ? .5 : 1) * (p.run.waiting(i) ? seen(p, n, q) : 1), s = w / z(q), x = px(n.lane() + .5, q), y = py(q);
            if (echo(i)) {
                if (rock) arc(x, y, s * .4, s * .2, s * .07, 0, Math.PI * 2, argb(k, c));
                else { double l = n.lane() + .07, e = n.lane() + .93, th = .019; patch(l, e, q - th, q - th * .45, argb(k, c), argb(k, c)); patch(l, e, q + th * .45, q + th, argb(k, c), argb(k, c)); patch(l, l + .05, q - th, q + th, argb(k, c), argb(k, c)); patch(e - .05, e, q - th, q + th, argb(k, c), argb(k, c)); }
                continue;
            }
            if (!miss) shine(x, y, s * .5, s * .3, c, k);
            if (rock) {
                double r = s * .43;
                oval(x, y + r * .14, r, r * .52, argb(k, 0x0C0A0A)); oval(x, y, r, r * .5, argb(k, 0xF4F1EA)); oval(x, y - r * .03, r * .84, r * .41, argb(k, c));
                oval(x, y - r * .2, r * .46, r * .24, argb(k, 0x15110F)); oval(x, y - r * .25, r * .4, r * .2, argb(k, 0xFFFFFF));
            } else {
                boolean star = Highway.middle(n.lane(), lanes);
                double l = n.lane() + .07, r = n.lane() + .93, th = .019, h = s * .13;
                patch(l - .03, r + .03, q - th * 1.7, q + th * 1.7, argb(.28 * k, c), argb(.28 * k, c));
                double fy = py(q - th);
                quad(px(l, q - th), fy, px(r, q - th), fy, px(r, q - th), fy + h * .55, px(l, q - th), fy + h * .55, argb(k, mix(c, 0, .5))); // the front of the bar
                patch(l, r, q - th, q + th, argb(k, c), argb(k, mix(c, 0xFFFFFF, .3)));
                patch(l + .1, r - .1, q - th * .35, q + th * .45, argb(k, mix(c, 0xFFFFFF, star ? .95 : .7)), argb(k, 0xFFFFFF));
            }
            if (n.kind() != Kind.NORMAL) badge(n.kind(), x, y - s * .12, s * .27, k);
        }
        for (int l = 0; l < lanes; l++) {
            double a = age(l);
            boolean held = p.run.held(l);
            if (a > .3 && !held) continue;
            double k = held ? .6 + .25 * Math.sin(now / 4e7) : 1 - a / .3, x = px(l + .5, 0);
            int c = color(l);
            Glow.begin(g);
            if (rock) { // flames
                for (int f = -3; f <= 3; f++) { double fx = x + f * w * .13, hh = w * (1.35 - Math.abs(f) * .27) * k * (1 + .3 * Math.sin(now / 3e7 + f * 2)), sway = w * .08 * Math.sin(now / 5e7 + f); Glow.quad(fx - w * .11, near, .75 * k, fx + w * .11, near, .75 * k, fx + sway, near - hh, 0, fx + sway, near - hh, 0, 0xFF5A14); Glow.quad(fx - w * .06, near, .8 * k, fx + w * .06, near, .8 * k, fx + sway, near - hh * .65, 0, fx + sway, near - hh * .65, 0, 0xFFD070); }
                Glow.spot(x, near, w * .62, w * .32, 0xFFE0A0, .8 * k);
            } else { // a pillar of light
                Glow.quad(px(l + .05, 0), near, .7 * k, px(l + .95, 0), near, .7 * k, px(l + .82, 0), near - w * 2.4, 0, px(l + .18, 0), near - w * 2.4, 0, c);
                Glow.quad(px(l + .32, 0), near, .5 * k, px(l + .68, 0), near, .5 * k, px(l + .58, 0), near - w * 1.7, 0, px(l + .42, 0), near - w * 1.7, 0, 0xFFFFFF);
                Glow.spot(x, near, w * .7, w * .22, 0xFFFFFF, .6 * k);
            }
            Glow.end();
        }
        for (int l = 0; l < lanes; l++) spark(l, px(l + .5, 0), near, w * .5);
        if (keys) for (int l = 0; l < lanes; l++) label(l, px(l + .5, 0), near + w * .42, 1);
        if (mine) meter(px(lanes, 0) + w * .1, near - w * .5);
        said(cx, y0 + (y1 - y0) * .5, mine ? 1.6 : 1.1);
    }
    /** How much Overdrive there is. */
    void meter(double x, double y) { if (!Tutorial.on()) Overdrive.meter(g, Math.min(x + 20, x1 - 20), Math.max(y0 + 20, y), p.run, t, beat); }

    // ---------------------------------------------------------------- Block Slicer

    private void blocks() {
        cx = (x0 + x1) / 2;
        w = Math.min((x1 - x0) / (lanes + 1.2), (y1 - y0) * .17);
        near = y1 - (y1 - y0) * .1;
        far = y0 + (y1 - y0) * .42;
        for (int i = 0; i < 6; i++) patch(-.1, lanes + .1, i / 6.0 - (i == 0 ? .1 : 0), (i + 1) / 6.0, argb((.35 + Config.now.cover * .5) * fade(i / 6.0), 0x0B0A14), argb((.35 + Config.now.cover * .5) * fade((i + 1) / 6.0), 0x0B0A14));
        for (int s = 0; s < 2; s++) { double u = s == 0 ? -.1 : lanes + .1; int c = s == 0 ? Highway.PINK : Highway.CYAN; for (int i = 0; i < 4; i++) patch(u - .03, u + .03, i / 4.0, (i + 1) / 4.0, argb(fade(i / 4.0), c), argb(fade((i + 1) / 4.0), c)); }
        for (int i = 0; i < 9; i++) { // gates of light rushing past
            double q = (Math.ceil(beat / 2) * 2 + i * 2 - beat) * 60000 / song.bpmAt(t) / show;
            if (q > 1 || q < 0) continue;
            double k = z(q), l = cx - (lanes / 2.0 + 1.1) * w / k, r = cx + (lanes / 2.0 + 1.1) * w / k, bot = py(q), top = bot - w * 3.4 / k;
            int c = argb(.55 * fade(q), i % 2 == 0 ? Highway.PINK : Highway.CYAN);
            line(l, bot, l, top, 3 / k, c); line(r, bot, r, top, 3 / k, c); line(l, top, r, top, 3 / k, c);
        }
        for (int l = 0; l < lanes; l++) { double k = pressed(l) ? .7 : .22; double[] c = slot(l, 0); double r = w * .42; int q = argb(k, color(l)); line(c[0] - r, c[1] - r, c[0] + r, c[1] - r, 1.4, q); line(c[0] + r, c[1] - r, c[0] + r, c[1] + r, 1.4, q); line(c[0] + r, c[1] + r, c[0] - r, c[1] + r, 1.4, q); line(c[0] - r, c[1] + r, c[0] - r, c[1] - r, 1.4, q); }
        int from = first(12000), to = last(show * 1.02);
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            double q = d(n);
            int c = tone(n), dir = Performers.dir(n.lane(), lanes);
            if (n.length() > 0 && (!hit(i) || p.run.holds(i))) { // a beam for the long ones
                double s = p.run.holds(i) ? 0 : Math.max(-.1, q), e = Math.min(1, (n.end() - t) / show);
                for (int k = 0; k < 6 && e > s; k++) { double a = s + (e - s) * k / 6, b = s + (e - s) * (k + 1) / 6; double[] u = slot(n.lane(), a), v = slot(n.lane(), b); double ra = w * .13 / z(a), rb = w * .13 / z(b); quad(u[0] - ra, u[1], argb(.75 * fade(a), c), u[0] + ra, u[1], argb(.75 * fade(a), c), v[0] + rb, v[1], argb(.75 * fade(b), c), v[0] - rb, v[1], argb(.75 * fade(b), c)); }
            }
            if (hit(i)) { // two halves falling apart
                double a = -q * show / 380;
                if (a < 0 || a > 1) continue;
                double[] s = slot(n.lane(), 0);
                double r = w * .42, out = a * w * .9, drop = a * a * w * 1.3;
                boolean flat = dir == 0 || dir == 3;
                for (int h = -1; h <= 1; h += 2) {
                    double x = s[0] + (flat ? 0 : h * out), y = s[1] + (flat ? h * out * .7 : 0) + drop;
                    if (flat) rect(x - r, h < 0 ? y - r : y + 1, x + r, h < 0 ? y - 1 : y + r, argb(.95 * (1 - a), c)); else rect(h < 0 ? x - r : x + 1, y - r, h < 0 ? x - 1 : x + r, y + r, argb(.95 * (1 - a), c));
                }
                if (a < .4) { double k = 1 - a / .4; if (flat) line(s[0] - w * 1.2, s[1], s[0] + w * 1.2, s[1], 4 * k, argb(k, 0xFFFFFF)); else line(s[0], s[1] - w * 1.2, s[0], s[1] + w * 1.2, 4 * k, argb(k, 0xFFFFFF)); }
                continue;
            }
            if (q < -.15) continue;
            boolean miss = p.run.missed(i);
            double k = fade(q) * (miss ? .4 : 1) * (p.run.waiting(i) ? seen(p, n, q) : 1), r = w * .42 / z(q);
            double[] f = slot(n.lane(), q), b = slot(n.lane(), q + .06);
            if (echo(i)) { box(f[0] - r, f[1] - r, f[0] + r, f[1] + r, Math.max(1.2, r * .13), argb(k, c)); sign(f[0], f[1], r * .5, dir, argb(k * .6, c)); continue; }
            if (!miss) shine(f[0], f[1], r * 1.1, r * 1.1, c, k);
            double br = w * .42 / z(q + .06);
            if (miss) c = 0x55525F;
            quad(f[0] - r, f[1] - r, f[0] + r, f[1] - r, b[0] + br, b[1] - br, b[0] - br, b[1] - br, argb(k, mix(c, 0xFFFFFF, .25)));
            if (b[0] + br > f[0] + r) quad(f[0] + r, f[1] - r, b[0] + br, b[1] - br, b[0] + br, b[1] + br, f[0] + r, f[1] + r, argb(k, mix(c, 0, .5)));
            if (b[0] - br < f[0] - r) quad(f[0] - r, f[1] - r, b[0] - br, b[1] - br, b[0] - br, b[1] + br, f[0] - r, f[1] + r, argb(k, mix(c, 0, .5)));
            rect(f[0] - r, f[1] - r, f[0] + r, f[1] + r, argb(k, mix(c, 0, .25)));
            rect(f[0] - r * .88, f[1] - r * .88, f[0] + r * .88, f[1] + r * .88, argb(k, c));
            if (n.kind().avoid()) badge(n.kind(), f[0], f[1], r * .6, k); else { sign(f[0], f[1], r * .62, dir, argb(k, 0xFFFFFF)); badge(n.kind(), f[0] + r * .62, f[1] - r * .62, r * .36, k); }
        }
        for (int l = 0; l < lanes; l++) { double[] q = slot(l, 0); spark(l, q[0], q[1], w * .5); }
        edges = new double[][]{{px(-.1, -.1), py(-.1), px(-.1, .9), py(.9)}, {px(lanes + .1, -.1), py(-.1), px(lanes + .1, .9), py(.9)}};
        if (keys) for (int l = 0; l < lanes; l++) { double[] s = slot(l, 0); label(l, s[0], s[1] + w * .62, .9); }
        if (mine) meter(cx + (lanes / 2.0 + .2) * w, near);
        said(cx, y0 + (y1 - y0) * .2, mine ? 1.7 : 1.1);
    }
    /** Where a block is: low ones for left and down, high ones for up and right... like a wave across the lanes. */
    private double[] slot(int lane, double d) { double k = z(d), h = switch (Performers.dir(lane, lanes)) { case 1 -> .55; case 2 -> 1.75; case 4 -> 2; default -> 1.15; }; return new double[]{cx + (lane + .5 - lanes / 2.0) * w * 1.04 / k, py(d) - h * w / k}; }
    /** A chunky arrowhead, or a dot for the middle. */
    void sign(double x, double y, double r, int dir, int c) {
        if (dir == 4) { oval(x, y, r * .6, r * .6, c); return; }
        double dx = dir == 0 ? -1 : dir == 3 ? 1 : 0, dy = dir == 1 ? 1 : dir == 2 ? -1 : 0;
        tri(x + dx * r, y + dy * r, x - dx * r * .5 - dy * r, y - dy * r * .5 + dx * r, x - dx * r * .5 + dy * r, y - dy * r * .5 - dx * r, c);
    }

    // ---------------------------------------------------------------- straight down: Key Machine, Piano Tiles

    private void columns() {
        boolean tiles = style == Style.TILES;
        cx = (x0 + x1) / 2;
        w = Math.min((x1 - x0) / (lanes + .4), tiles ? 52 : 34);
        double l0 = cx - lanes * w / 2, line = y1 - (y1 - y0) * (tiles ? .2 : .17), top = y0, len = line - top, th = tiles ? Math.max(26, len * .17) : 7;
        rect(l0 - 3, top, l0 + lanes * w + 3, y1, tiles ? argb(.55 + Config.now.cover * .4, 0xF4F1FA) : argb(.6 + Config.now.cover * .4, 0x07060D));
        for (int l = 0; l < lanes; l++) {
            double x = l0 + l * w;
            if (!tiles && l % 2 == 1) rect(x, top, x + w, y1, 0x18FFFFFF);
            rect(x - .5, top, x + .5, y1, tiles ? 0x50605870 : 0x50FFFFFF);
            if (pressed(l) || age(l) < .15) { double k = pressed(l) ? 1 : 1 - age(l) / .15; quad(x, line, argb(.6 * k, color(l)), x + w, line, argb(.6 * k, color(l)), x + w, top + len * .3, argb(0, color(l)), x, top + len * .3, argb(0, color(l))); }
        }
        rect(l0 + lanes * w - .5, top, l0 + lanes * w + .5, y1, 0x50FFFFFF);
        double b0 = Math.ceil(beat / 4) * 4;
        for (int i = 0; i < 12; i++) { double q = (b0 + i * 4 - beat) * 60000 / song.bpmAt(t) / show; if (q > 1) break; rect(l0, line - len * q - .5, l0 + lanes * w, line - len * q + .5, tiles ? 0x40302840 : 0x60FFFFFF); }
        int from = first(12000), to = last(show * 1.1);
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            double q = d(n), x = l0 + n.lane() * w, y = line - len * q;
            boolean hold = p.run.holds(i), miss = p.run.missed(i);
            if (tiles) {
                double h = Math.max(th, n.length() / show * len), a = y - h, b = y;
                if (b < top - 2 || a > y1) continue;
                a = Math.max(top, a); b = Math.min(y1, b);
                if (b <= a) continue;
                if (echo(i)) { box(x + 1.5, a + 1, x + w - 1.5, b - 1, 2, argb(1, tone(n))); continue; }
                int c = miss ? 0xD84A5A : hit(i) && !hold ? 0xB9B4C8 : 0x17131F;
                rect(x + 1.5, a + 1, x + w - 1.5, b - 1, argb(hit(i) && !hold ? .5 : 1, c));
                if (n.length() > 0) line(x + w / 2, a + 6, x + w / 2, b - 8, 2, argb(.8, tone(n)));
                if (!hit(i) || hold) rect(x + 1.5, b - 4, x + w - 1.5, b - 1, argb(1, tone(n)));
                if (hold) rect(x + 1.5, Math.max(a, line - 3), x + w - 1.5, b - 1, argb(.8, tone(n)));
                if (!hit(i) && !miss) { badge(n.kind(), x + w / 2, b - Math.min(th, b - a) / 2, w * .24, 1); if (boost) shine(x + w / 2, b - 6, w * .5, 9, c == 0x17131F ? tone(n) : c, 1); }
                continue;
            }
            int c = miss ? 0x55525F : tone(n, 0) != 0 ? tone(n, 0) : Highway.middle(n.lane(), lanes) ? Highway.GOLD : n.lane() % 2 == 0 ? 0xF1F4FF : 0x4F9BFF;
            if (echo(i)) { if (y > top) box(x + 1, y - th / 2, x + w - 1, y + th / 2, 1.4, argb(1, c)); if (n.length() > 0) { double e = Math.max(top, line - len * (n.end() - t) / show); if (y > e) box(x + 4, e, x + w - 4, y, 1, argb(.7, c)); } continue; }
            if (n.length() > 0 && (!hit(i) || hold)) { double e = Math.max(top, line - len * (n.end() - t) / show), s = hold ? line : Math.min(line + 20, y); if (s > e) { rect(x + 3, e, x + w - 3, s, argb(hold ? .85 : .5, c)); rect(x + w * .4, e, x + w * .6, s, argb(.5, 0xFFFFFF)); } }
            if (hit(i) || q < -.15 || y < top) continue;
            rect(x + 1, y - th / 2, x + w - 1, y + th / 2, argb(1, mix(c, 0, .35))); rect(x + 2, y - th / 2 + 1, x + w - 2, y + th / 2 - 1, argb(1, c)); rect(x + 3, y - th / 2 + 1, x + w - 3, y - th / 2 + 2.4, 0x90FFFFFF);
            if (!miss) { shine(x + w / 2, y, w * .5, th * 1.1, c, 1); badge(n.kind(), x + w / 2, y, w * .25, 1); }
        }
        for (int l = 0; l < lanes; l++) spark(l, l0 + (l + .5) * w, line, w * .55);
        edges = new double[][]{{l0 - 3, y1, l0 - 3, top}, {l0 + lanes * w + 3, y1, l0 + lanes * w + 3, top}};
        rect(l0 - 3, line - 1.5, l0 + lanes * w + 3, line + 1.5, argb(.7 + .3 * pulse(), tiles ? Highway.PINK : 0xFF3344));
        for (int l = 0; l < lanes; l++) {
            double x = l0 + l * w, a = age(l);
            if (!tiles) { // the keyboard
                boolean black = l % 2 == 1;
                rect(x + 1, line + 5, x + w - 1, y1 - (black ? 10 : 2), pressed(l) ? argb(1, color(l)) : black ? 0xFF22202E : 0xFFE9E6F4);
            }
            if (a < .22) { double k = 1 - a / .22; oval(x + w / 2, line, w * (.5 + .5 * (1 - k)), w * (.5 + .5 * (1 - k)) * .7, argb(.9 * k, 0xFFFFFF), argb(0, color(l))); }
            if (keys) label(l, x + w / 2, y1 - 14, 1);
        }
        if (mine) meter(l0 + lanes * w + 4, line - 20);
        said(cx, y0 + (y1 - y0) * .42, mine ? 1.7 : 1.1);
    }

    // ---------------------------------------------------------------- Live Band

    private static final int AMBER = 0xFFB43A, SKY = 0x3FA9FF, ROSE = 0xFF5FA8;
    /** The others in the band, drums first. */
    private List<dev.rhythmmod.song.Part> mates() {
        List<dev.rhythmmod.song.Part> l = new java.util.ArrayList<>();
        for (dev.rhythmmod.song.Chart c : song.charts.values()) if (c.parts.containsValue(p.part)) { for (dev.rhythmmod.song.Part q : c.parts.values()) if (q != p.part && !q.notes.isEmpty()) l.add(q); break; }
        l.sort(java.util.Comparator.comparingInt(q -> { String n = (q.id + " " + q.instrument).toLowerCase(); return n.contains("drum") || n.contains("cajon") ? 0 : n.contains("bass") ? 2 : 1; }));
        return l.size() > 2 ? l.subList(0, 2) : l;
    }
    /** A lit board on the stage: the lanes, the strip the notes land on, and the frame. */
    private void board(double a, double b, double top, double bottom, double line, int n, int c, double k) {
        rect(a, top, b, bottom, argb(.5 + Config.now.cover * .42, 0x05050D));
        quad(a, line - (line - top) * .5, argb(0, c), b, line - (line - top) * .5, argb(0, c), b, line, argb(.16 * k + .1 * k * pulse(), c), a, line, argb(.16 * k + .1 * k * pulse(), c));
        for (int i = 1; i < n; i++) rect(a + (b - a) * i / n - .5, top, a + (b - a) * i / n + .5, bottom, argb(.35 * k, c));
        double b0 = Math.ceil(beat);
        for (int i = 0; i < 24; i++) { double q = (b0 + i - beat) * 60000 / song.bpmAt(t) / show; if (q > 1) break; boolean bar = Math.floorMod((long) (b0 + i), 4) == 0; rect(a, line - (line - top) * q - .4, b, line - (line - top) * q + .4, argb((bar ? .4 : .15) * k, 0xFFFFFF)); }
        box(a - 2.5, top - 2.5, b + 2.5, bottom + 2.5, 2.5, argb(k, mix(c, 0, .15)));
        box(a - 3.5, top - 3.5, b + 3.5, bottom + 3.5, 1, argb(.6 * k, mix(c, 0xFFFFFF, .6)));
    }
    private void live() {
        boolean band = mine && Session.players.values().stream().noneMatch(q -> !q.bot && q.side != p.side && q != p);
        List<dev.rhythmmod.song.Part> mates = band ? mates() : List.of();
        double wide = x1 - x0, tall = y1 - y0, mid = Math.min(lanes * 48, wide * (mates.isEmpty() ? .8 : .36)), gap = 10, side = Math.min(wide * .26, 96);
        cx = (x0 + x1) / 2;
        double a = cx - mid / 2, b = cx + mid / 2, top = y0 + 16, line = y1 - tall * .13, len = line - top;
        w = mid / lanes;
        // bandmates: smaller, dimmer, and they never miss
        for (int m = 0; m < mates.size(); m++) {
            dev.rhythmmod.song.Part q = mates.get(m);
            int n = m == 0 ? 2 : 3, c = m == 0 ? AMBER : ROSE;
            double l = m == 0 ? a - gap - side : b + gap, r = l + side, s = side / n, mt = top + tall * .1, ml = mt + (line - mt), h = ml - mt;
            board(l, r, mt, y1 - 4, ml, n, c, .7);
            int i = 0, z = q.notes.size();
            for (int hi = z; i < hi; ) { int v = (i + hi) >>> 1; if (q.notes.get(v).time() < t - 5000) i = v + 1; else hi = v; }
            double[] hot = new double[n];
            for (; i < z; i++) {
                Note o = q.notes.get(i);
                double d0 = (o.time() - t) / show, d1 = (Math.max(o.end(), o.time() + (m == 1 ? 110 : 0)) - t) / show;
                if (d0 > 1) break;
                if (o.kind().avoid()) continue;
                int u = Math.min(n - 1, o.lane() * n / Math.max(1, q.lanes));
                if (d0 <= 0) hot[u] = Math.max(hot[u], t < o.end() ? 1 : 1 - (t - o.time()) / 200);
                double lo = Math.min(ml, ml - h * d0), hiY = Math.max(mt, ml - h * d1), ux = l + s * u;
                if (d1 > 0 && lo - hiY > 2) rect(ux + s * .3, hiY, ux + s * .7, lo, argb(.55, c));
                if (d0 > 0) { rect(ux + 2, ml - h * d0 - 2, ux + s - 2, ml - h * d0 + 2, argb(.85, mix(c, 0xFFFFFF, .35))); }
            }
            for (int u = 0; u < n; u++) { rect(l + s * u + 2, ml - 1.5, l + s * (u + 1) - 2, ml + 1.5, argb(.55 + .45 * Math.max(0, hot[u]), mix(c, 0xFFFFFF, .5 * Math.max(0, hot[u])))); if (hot[u] > .02) shine(l + s * (u + .5), ml, s * .6, 7, c, hot[u]); }
            if (keys) text(q.name, (l + r) / 2, y1 - 14, .9, 0xFFFFFFFF);
        }
        board(a, b, top, y1, line, lanes, SKY, 1);
        for (int l = 0; l < lanes; l++) if (pressed(l) || age(l) < .15) { double k = pressed(l) ? .5 : .5 * (1 - age(l) / .15), x = a + l * w; quad(x + 1, line, argb(k, SKY), x + w - 1, line, argb(k, SKY), x + w - 1, line - len * .45, argb(0, SKY), x + 1, line - len * .45, argb(0, SKY)); }
        // the strip they land on
        for (int l = 0; l < lanes; l++) { boolean on = pressed(l); rect(a + l * w + 3, line - 4, a + (l + 1) * w - 3, line + 4, argb(on ? .95 : .4, on ? 0xFFFFFF : SKY)); box(a + l * w + 3, line - 4, a + (l + 1) * w - 3, line + 4, 1, argb(.95, mix(SKY, 0xFFFFFF, .6))); }
        int from = first(12000), to = last(show * 1.05);
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            double q = d(n), x = a + n.lane() * w, y = line - len * q;
            boolean hold = p.run.holds(i), miss = p.run.missed(i);
            int c = miss ? 0x5A5868 : tone(n, 0xFFFFFF);
            if (n.length() > 0 && (!hit(i) || hold)) {
                double e = Math.max(top, line - len * (n.end() - t) / show), s = hold ? line : Math.min(line + 16, y);
                if (s > e) { rect(x + w * .3, e, x + w * .7, s, argb(hold ? .95 : miss ? .35 : .6, hold ? 0xFFE27A : miss ? c : SKY)); if (hold) shine(x + w / 2, line, w * .5, 10, 0xFFD34A, .8); }
            }
            if (hit(i) || q < -.15 || y < top) continue;
            if (echo(i)) { box(x + 4, y - 4, x + w - 4, y + 4, 1.4, argb(1, c)); continue; }
            rect(x + 3, y - 4.5, x + w - 3, y + 4.5, argb(1, miss ? 0x2A2836 : 0x0C2A55));
            rect(x + 4, y - 3.5, x + w - 4, y + 3.5, argb(1, c));
            rect(x + 4, y + .5, x + w - 4, y + 3.5, argb(.45, miss ? c : SKY));
            if (!miss) { shine(x + w / 2, y, w * .5, 7, n.kind() == Kind.NORMAL ? SKY : c, .8); badge(n.kind(), x + w / 2, y, w * .18, 1); }
        }
        // a perfect one goes up in gold
        for (int l = 0; l < lanes; l++) {
            double g0 = age(l), x = a + (l + .5) * w;
            spark(l, x, line, w * .4);
            if (g0 > .28) continue;
            double k = 1 - g0 / .28, r = w * (.35 + .4 * (1 - k));
            int c = p.said == dev.rhythmmod.song.Run.Judge.SICK ? 0xFFD34A : 0xFFFFFF;
            for (int s = -1; s <= 1; s += 2) rect(x - r, line + s * (4 + 9 * (1 - k)) - 1, x + r, line + s * (4 + 9 * (1 - k)) + 1, argb(k, c));
            shine(x, line, r * 1.2, 16 * k, c, k);
        }
        edges = new double[][]{{a - 3, y1, a - 3, top}, {b + 3, y1, b + 3, top}};
        if (keys) for (int l = 0; l < lanes; l++) label(l, a + (l + .5) * w, y1 - 13, 1.1);
        // the sign over it, with bulbs that run round on the beat
        if (mine) {
            double sw = Math.min(mid * .5, 62), sy = top - 13;
            rect(cx - sw, sy - 9, cx + sw, sy + 9, 0xFF1A1020); box(cx - sw, sy - 9, cx + sw, sy + 9, 1.2, argb(1, AMBER));
            int bulbs = 9;
            for (int i = 0; i < bulbs; i++) for (int s = -1; s <= 1; s += 2) { boolean on = Math.floorMod(i + (long) Math.floor(beat * 2), 3) == 0; double bx = cx - sw + 5 + (sw * 2 - 10) * i / (bulbs - 1); oval(bx, sy + s * 6.4, 1.3, 1.3, argb(1, on ? 0xFFF0B0 : 0x6A4A20)); }
            text("ON AIR", cx, sy, .95, argb(1, mix(0xFF4A4A, 0xFFFFFF, .35 * pulse())));
            meter(mates.size() > 1 ? b + gap + side + 4 : b + 6, line - 20);
        }
        said(cx, y0 + tall * .42, mine ? 1.5 : 1.1);
    }

    // ---------------------------------------------------------------- from the side: Festival Drum, Runner, Sheet Music

    private void drum() {
        double h = Math.min(64, (y1 - y0) * .8), cy = (y0 + y1) / 2, hx = x0 + Math.min(120, (x1 - x0) * .2), len = x1 - hx + h;
        rect(x0, cy - h / 2 - 3, x1, cy + h / 2 + 3, 0xFF0B0A14); rect(x0, cy - h / 2, x1, cy + h / 2, 0xFF2C2833);
        double b0 = Math.ceil(beat / 4) * 4;
        for (int i = 0; i < 12; i++) { double x = hx + (b0 + i * 4 - beat) * 60000 / song.bpmAt(t) / show * len; if (x > x1) break; rect(x - .5, cy - h / 2, x + .5, cy + h / 2, 0x90FFFFFF); }
        int red = 0xF5502C, blue = 0x3FA9F5;
        for (int k = 0; k < 2; k++) { double a = 99; for (int l = 0; l < lanes; l++) if (kind(style, l, lanes) == k) a = Math.min(a, age(l)); if (a < .2) rect(x0, cy - h / 2, x1, cy + h / 2, argb(.35 * (1 - a / .2), k == 0 ? red : blue)); }
        circle(hx, cy, h * .3, 2, 0xC0FFFFFF); circle(hx, cy, h * .44, 1.5, 0x70FFFFFF); oval(hx, cy, h * .18, h * .18, 0x50FFFFFF);
        int from = first(12000), to = last(show * 1.1);
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            double x = hx + d(n) * len, r = h * .29;
            boolean twin = !p.run.pairs() && (i > 0 && notes.get(i - 1).time() == n.time() || i + 1 < notes.size() && notes.get(i + 1).time() == n.time());
            int c = kind(style, n.lane(), lanes) == 0 ? red : blue;
            if (echo(i)) { if (x > x0) circle(x, cy, r * 1.4, 2.6, argb(1, c)); continue; }
            if (n.length() > 0 && (!hit(i) || p.run.holds(i))) { double e = hx + (n.end() - t) / show * len, s = p.run.holds(i) ? hx : x; if (e > s) { rect(s, cy - r, e, cy + r, 0xFFFFC53A); oval(e, cy, r, r, 0xFFFFC53A); line(s, cy - r, e, cy - r, 2, 0xFFFFFFFF); line(s, cy + r, e, cy + r, 2, 0xFFFFFFFF); } }
            if (hit(i)) { double a = -d(n) * show / 420; if (a >= 0 && a < 1) face(hx + (x1 - hx) * .5 * a, cy - Math.sin(a * Math.PI * .6) * h * 1.5, r, c, 1 - a); continue; }
            if (x < x0 - r) continue;
            if (n.kind().avoid()) badge(n.kind(), x, cy, r * .8, 1); else { face(x, cy, twin ? r * 1.42 : r, p.run.missed(i) ? 0x6A6670 : c, p.run.missed(i) ? .6 : 1); badge(n.kind(), x + r * .7, cy - r * .7, r * .42, 1); }
            if (!p.run.missed(i)) shine(x, cy, r, r, c, .8);
        }
        for (int l = 0; l < lanes; l++) spark(l, hx, cy, h * .42);
        edges = new double[][]{{x0, cy - h / 2 - 2, x1, cy - h / 2 - 2}, {x0, cy + h / 2 + 2, x1, cy + h / 2 + 2}};
        // the drum itself
        double dx = x0 + (hx - x0) * .32;
        rect(x0, cy - h / 2 - 3, x0 + (hx - x0) * .62, cy + h / 2 + 3, 0xFFB5352A);
        double dr = h * .4;
        oval(dx, cy, dr + 3, dr + 3, 0xFF2A1712); oval(dx, cy, dr, dr, 0xFFF3E6CC);
        for (int l = 0; l < lanes; l++) { boolean in = kind(style, l, lanes) == 0, right = l * 2 >= lanes; double k = pressed(l) ? 1 : Math.max(0, 1 - age(l) / .15); if (k <= 0) continue; double a = right ? -Math.PI / 2 : Math.PI / 2; if (in) { for (int j = 0; j < 8; j++) tri(dx, cy, dx + Math.cos(a + j * Math.PI / 8) * dr * .8, cy + Math.sin(a + j * Math.PI / 8) * dr * .8, dx + Math.cos(a + (j + 1) * Math.PI / 8) * dr * .8, cy + Math.sin(a + (j + 1) * Math.PI / 8) * dr * .8, argb(.85 * k, red)); } else arc(dx, cy, dr, dr, 6, a, a + Math.PI, argb(k, blue)); }
        if (keys || Session.time() < 0) text("inside: " + names(0) + "   outside: " + names(1), (x0 + x1) / 2, cy + h / 2 + 11, 1, 0xFFFFFFFF);
        if (mine) meter(x1 - 40, cy - h / 2 - 22);
        said(hx, cy - h / 2 - 28, 1.4);
    }
    private String names(int kind) { StringBuilder s = new StringBuilder(); for (int l = 0; l < lanes; l++) if (kind(style, l, lanes) == kind) s.append(s.isEmpty() ? "" : " ").append(Tutorial.key(l, lanes)); return s.toString(); }
    private void face(double x, double y, double r, int c, double a) {
        oval(x, y, r + 2, r + 2, argb(a, 0x15121C)); oval(x, y, r, r, argb(a, 0xFFF6E6)); oval(x, y, r * .8, r * .8, argb(a, c));
        for (int s = -1; s <= 1; s += 2) oval(x + s * r * .32, y - r * .1, r * .12, r * .16, argb(a, 0x15121C));
        arc(x, y + r * .1, r * .3, r * .3, r * .1, .3, Math.PI - .3, argb(a, 0x15121C));
    }

    private void runner() {
        double h = Math.min(120, (y1 - y0)), cy = (y0 + y1) / 2, hx = x0 + Math.min(130, (x1 - x0) * .24), len = x1 - hx + 30, r = h * .15;
        double[] row = {cy + h * .24, cy - h * .2};
        quad(x0, cy - h / 2, argb(.25 + Config.now.cover * .5, 0x2B1B52), x1, cy - h / 2, argb(.25 + Config.now.cover * .5, 0x2B1B52), x1, cy + h / 2, argb(.35 + Config.now.cover * .6, 0x7A2C78), x0, cy + h / 2, argb(.35 + Config.now.cover * .6, 0x7A2C78));
        rect(x0, row[0] + r, x1, row[0] + r + 3, 0xFFFFB6E6);
        double run = beat * 26;
        for (int i = -1; i < (x1 - x0) / 26 + 1; i++) { double x = x0 + i * 26 - (run % 26); quad(Math.max(x0, x), row[0] + r + 3, Math.min(x1, x + 13), row[0] + r + 3, Math.min(x1, x + 9), cy + h / 2, Math.max(x0, x - 4), cy + h / 2, 0x40FFFFFF); }
        int[] col = {Highway.PINK, Highway.CYAN};
        for (int k = 0; k < 2; k++) {
            boolean on = false;
            double a = 99;
            for (int l = 0; l < lanes; l++) if (kind(style, l, lanes) == k) { on |= pressed(l); a = Math.min(a, age(l)); }
            circle(hx, row[k], r * 1.05, on ? 4 : 2, argb(.95, col[k])); circle(hx, row[k], r * .55, 1.5, argb(.6, 0xFFFFFF));
            if (a < .25) { double q = 1 - a / .25; for (int i = 0; i < 8; i++) { double an = i * Math.PI / 4 + .3; line(hx + Math.cos(an) * r * (1.6 - q), row[k] + Math.sin(an) * r * (1.6 - q), hx + Math.cos(an) * r * (2.3 - q), row[k] + Math.sin(an) * r * (2.3 - q), 3 * q, argb(q, col[k])); } }
        }
        int from = first(12000), to = last(show * 1.1);
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            int k = kind(style, n.lane(), lanes);
            double q = d(n), x = hx + q * len, y = row[k];
            if (echo(i)) { if (x > x0) box(x - r, y - r, x + r, y + r, 2, argb(1, k == 0 ? 0x6FD04A : 0x8E6BFF)); continue; }
            if (n.length() > 0 && (!hit(i) || p.run.holds(i))) { double e = hx + (n.end() - t) / show * len, s = p.run.holds(i) ? hx : x; if (e > s) { rect(s, y - r * .35, e, y + r * .35, argb(.8, col[k])); rect(s, y - r * .1, e, y + r * .1, 0xC0FFFFFF); oval(e, y, r * .6, r * .6, argb(1, col[k])); } }
            boolean gone = hit(i);
            double a = -q * show / 380;
            if (gone && (a < 0 || a >= 1) || !gone && x < x0 - r) continue;
            double hop = Math.abs(Math.sin(beat * Math.PI + i)), sq = 1 - .22 * (1 - hop);
            if (gone) { x = hx + a * 90; y -= Math.sin(a * 2.4) * h * .5; }
            double al = gone ? 1 - a : p.run.missed(i) ? .45 : 1;
            if (n.kind().avoid() && !gone) { badge(n.kind(), x, y, r * .8, al); continue; }
            slime(x, y + (gone ? 0 : r * (1 - sq) - (k == 1 ? hop * 5 : 0)), r, sq, k == 0 ? 0x6FD04A : 0x8E6BFF, al, k == 1);
            if (!gone && !p.run.missed(i)) { badge(n.kind(), x + r * .8, y - r * .8, r * .42, 1); shine(x, y, r, r, k == 0 ? 0x6FD04A : 0x8E6BFF, .7); }
        }
        for (int l = 0; l < lanes; l++) spark(l, hx, row[kind(style, l, lanes)], r * 1.4);
        edges = new double[][]{{x0, cy - h / 2, x1, cy - h / 2}, {x0, cy + h / 2, x1, cy + h / 2}};
        if (keys || Session.time() < 0) { text("air: " + names(1), hx, row[1] - r * 1.7, 1, 0xFFFFFFFF); text("ground: " + names(0), hx, cy + h / 2 - 5, 1, 0xFFFFFFFF); }
        if (mine) meter(x1 - 40, cy - h / 2 - 18);
        said(hx + 90, cy, 1.5);
    }
    private void slime(double x, double y, double r, double sq, int c, double a, boolean wings) {
        double w = r / Math.sqrt(sq), h = r * sq;
        if (wings) for (int s = -1; s <= 1; s += 2) { double f = Math.sin(now / 6e7) * r * .4; tri(x + s * w * .7, y - h * .3, x + s * w * 1.8, y - h * .9 + f, x + s * w * 1.4, y + h * .2 + f * .5, argb(.85 * a, 0xE8E0FF)); }
        rect(x - w, y - h, x + w, y + h, argb(.55 * a, c)); rect(x - w * .72, y - h * .72, x + w * .72, y + h * .72, argb(a, mix(c, 0, .15)));
        line(x - w, y - h, x + w, y - h, 1.5, argb(a, mix(c, 0xFFFFFF, .5)));
        for (int s = -1; s <= 1; s += 2) rect(x - w * .1 + s * w * .38 - w * .12, y - h * .35, x - w * .1 + s * w * .38 + w * .12, y - h * .02, argb(a, 0x14121F));
        rect(x - w * .25, y + h * .2, x + w * .05, y + h * .38, argb(a, 0x14121F));
    }

    private void sheet() {
        double h = Math.min(84, y1 - y0), cy = (y0 + y1) / 2, gap = h / 9, hx = x0 + Math.min(110, (x1 - x0) * .2), len = x1 - hx + 20;
        rect(x0, cy - h / 2, x1, cy + h / 2, argb(.72 + Config.now.cover * .28, 0xF6EFDC));
        rect(x0, cy - h / 2, x1, cy - h / 2 + 1.5, 0xFFB79A62); rect(x0, cy + h / 2 - 1.5, x1, cy + h / 2, 0xFFB79A62);
        for (int i = -2; i <= 2; i++) rect(x0, cy + i * gap - .4, x1, cy + i * gap + .4, 0xFF3A3040);
        double b0 = Math.ceil(beat / 4) * 4 - 4;
        for (int i = 0; i < 14; i++) { double x = hx + (b0 + i * 4 - beat) * 60000 / song.bpmAt(t) / show * len - gap; if (x > x1) break; if (x > x0) rect(x - .5, cy - 2 * gap, x + .5, cy + 2 * gap, 0xFF3A3040); }
        // a curl of a clef
        double kx = x0 + 22; line(kx, cy - gap * 3.2, kx + 1, cy + gap * 3, 2, 0xFF2A2233); circle(kx, cy + gap * .8, gap * 1.05, 2, 0xFF2A2233); arc(kx + 1, cy - gap * 2, gap * .8, gap * 1.3, 2, -Math.PI / 2, Math.PI * .7, 0xFF2A2233); oval(kx - 2, cy + gap * 3, gap * .45, gap * .45, 0xFF2A2233);
        quad(hx - 6, cy - h / 2, argb(.35, Highway.PINK), hx + 6, cy - h / 2, argb(.35, Highway.PINK), hx + 6, cy + h / 2, argb(.35, Highway.PINK), hx - 6, cy + h / 2, argb(.35, Highway.PINK)); rect(hx - 1, cy - h / 2, hx + 1, cy + h / 2, argb(1, Highway.PINK));
        int from = first(12000), to = last(show * 1.1);
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            double x = hx + d(n) * len, y = cy + (2 - (n.lane() + .5) * 4.0 / lanes) * gap;
            int c = p.run.missed(i) ? 0xB7AEA0 : mix(tone(n), 0, .25);
            if (echo(i)) { if (x > x0 + 34) arc(x, y, gap * .7, gap * .5, 1.6, 0, Math.PI * 2, argb(1, c)); continue; }
            if (n.length() > 0 && (!hit(i) || p.run.holds(i))) { double e = hx + (n.end() - t) / show * len, s = p.run.holds(i) ? hx : x; if (e > s) rect(s, y - gap * .18, e, y + gap * .18, argb(.75, c)); }
            if (hit(i)) { double a = -d(n) * show / 350; if (a >= 0 && a < 1) { oval(hx, y, gap * (.8 + a * 2), gap * (.8 + a * 2), argb(.6 * (1 - a), tone(n)), argb(0, tone(n))); note(hx, y - a * gap * 3, gap, c, 1 - a); } continue; }
            if (x > x0 + 34) { if (n.kind().avoid()) badge(n.kind(), x, y, gap * .8, 1); else { note(x, y, gap, c, 1); badge(n.kind(), x + gap, y - gap, gap * .55, 1); } if (boost) shine(x, y, gap, gap, c, .6); }
        }
        edges = new double[][]{{x0, cy - h / 2, x1, cy - h / 2}, {x0, cy + h / 2, x1, cy + h / 2}};
        for (int l = 0; l < lanes; l++) { double y = cy + (2 - (l + .5) * 4.0 / lanes) * gap; spark(l, hx, y, gap * 1.6); if (pressed(l)) oval(hx, y, gap * .8, gap * .8, argb(.6, color(l))); if (keys) text(Tutorial.key(l, lanes), hx - 22, y, .8, argb(1, mix(color(l), 0, .4))); }
        if (mine) meter(x1 - 40, cy - h / 2 - 22);
        said(hx + 10, cy - h / 2 - 26, 1.4);
    }
    private void note(double x, double y, double gap, int c, double a) {
        double r = gap * .72;
        quad(x - r * 1.1, y + r * .35, x - r * .4, y - r * .75, x + r * 1.1, y - r * .35, x + r * .4, y + r * .75, argb(a, c)); oval(x, y, r * .95, r * .72, argb(a, c));
        boolean down = y < (y0 + y1) / 2;
        double sx = down ? x - r * .95 : x + r * .95;
        rect(sx - .8, down ? y : y - gap * 2.6, sx + .8, down ? y + gap * 2.6 : y, argb(a, c));
    }

    // ---------------------------------------------------------------- all over the place: Circles, Targets

    /** Each note's spot: wanders about, further when there's more time, and never far from its lane's side. */
    private double[] spot(int i, double r) {
        Note n = notes.get(i);
        double k = i * 2.399963 + n.lane() * .7, side = (n.lane() + .5) / lanes, beatAt = song.beatAt(n.time());
        double u = .5 + .34 * Math.sin(beatAt * .55 + side * 1.2) + .12 * Math.cos(k) , v = .5 + .3 * Math.cos(beatAt * .8 + side * 2.4) + .16 * Math.sin(k * 1.3);
        double mx = r * 1.4, my = r * 1.4 + 6;
        return new double[]{x0 + mx + Math.max(0, Math.min(1, u)) * (x1 - x0 - mx * 2), y0 + my + Math.max(0, Math.min(1, v)) * (y1 - y0 - my * 2)};
    }
    private void places() {
        boolean osu = style == Style.CIRCLES;
        double r = Math.min(26, Math.min(x1 - x0, y1 - y0) * .1), ahead = osu ? .62 : .75;
        soft(0x0B0A14, 0x0B0A14, .85);
        int from = first(12000), to = last(show * ahead);
        if (osu) for (int i = Math.max(from, 1); i < to; i++) { // dots leading the way
            if (hit(i) || notes.get(i).time() - notes.get(i - 1).time() > 900 || notes.get(i).time() == notes.get(i - 1).time() || !p.run.waiting(i)) continue;
            double[] a = spot(i - 1, r), b = spot(i, r);
            double l = Math.hypot(b[0] - a[0], b[1] - a[1]);
            for (double s = r * 1.3; s < l - r * 1.2; s += 9) oval(a[0] + (b[0] - a[0]) * s / l, a[1] + (b[1] - a[1]) * s / l, 1.2, 1.2, 0x90FFFFFF);
        }
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            double q = d(n) / ahead;
            boolean hold = p.run.holds(i), miss = p.run.missed(i);
            double[] s = spot(i, r);
            int c = tone(n);
            if (hit(i) && t - n.time() < 260) spark(n.lane(), s[0], s[1], r * 1.2);
            if (hit(i) && !hold) { double a = (t - Math.max(n.time(), n.end())) / 260; if (a >= 0 && a < 1) { circle(s[0], s[1], r * (1 + a * .7), 3 * (1 - a), argb(1 - a, c)); oval(s[0], s[1], r * (1 + a * .4), r * (1 + a * .4), argb(.5 * (1 - a), 0xFFFFFF), argb(0, c)); } continue; }
            double k = miss ? Math.max(0, 1 - (t - n.time() - 165) / 250) : Math.min(1, (1 - q) * 3);
            if (k <= 0) continue;
            if (echo(i)) { circle(s[0], s[1], r * .92, 2.4, argb(k, c)); if (k > .1) text(Tutorial.key(n.lane(), lanes), s[0], s[1], r / 14, argb(k * .8, c)); continue; }
            double[] e = null;
            if (n.length() > 0) { // a slide to follow
                double an = i * 2.4, l = Math.min(r * 5, r * 1.5 + n.length() / show * (x1 - x0) * .4);
                e = new double[]{Math.max(x0 + r, Math.min(x1 - r, s[0] + Math.cos(an) * l)), Math.max(y0 + r, Math.min(y1 - r, s[1] + Math.sin(an) * l))};
                line(s[0], s[1], e[0], e[1], r * 2, argb(.35 * k, c)); oval(e[0], e[1], r, r, argb(.35 * k, c)); line(s[0], s[1], e[0], e[1], r * 1.5, argb(.5 * k, 0x0E0C18)); circle(e[0], e[1], r * .9, 2, argb(.9 * k, 0xFFFFFF));
            }
            double[] at = s;
            if (hold && e != null) { double f = Math.max(0, Math.min(1, (t - n.time()) / n.length())); at = new double[]{s[0] + (e[0] - s[0]) * f, s[1] + (e[1] - s[1]) * f}; circle(at[0], at[1], r * 1.35, 2.5, argb(.9, Highway.GOLD)); }
            if (osu) {
                oval(at[0], at[1], r, r, argb(k, 0xFFFFFF)); oval(at[0], at[1], r * .88, r * .88, argb(k, mix(miss ? 0x55525F : c, 0, .1)), argb(k, mix(miss ? 0x55525F : c, 0, .45)));
                if (!hold && !miss) circle(s[0], s[1], r * (1 + 2.6 * Math.max(0, q)), 2, argb(k, c));
                if (n.kind().avoid()) badge(n.kind(), at[0], at[1], r * .7, k); else { if (k > .1) text(Tutorial.key(n.lane(), lanes), at[0], at[1], r / 14, argb(k, 0xFFFFFF)); badge(n.kind(), at[0] + r * .75, at[1] - r * .75, r * .38, k); }
                if (!miss) shine(at[0], at[1], r, r, c, k * .9);
            } else {
                int dir = Performers.dir(n.lane(), lanes);
                circle(s[0], s[1], r * .95, 2.5, argb(.9 * k, 0xFFFFFF)); oval(s[0], s[1], r * .85, r * .85, argb(.55 * k, 0x0E0C18)); shape(s[0], s[1], r * .62, dir, argb(.5 * k, c));
                double hand = -Math.PI / 2 - 2 * Math.PI * Math.max(0, q);
                if (!hold && !miss) line(s[0], s[1], s[0] + Math.cos(hand) * r * .85, s[1] + Math.sin(hand) * r * .85, 2, argb(k, 0xFFFFFF));
                // in on a curve, from its own side
                double an = i * 2.4 + n.lane(), f = Math.max(0, q), dist = f * Math.max(x1 - x0, y1 - y0) * .8, bend = Math.sin(f * Math.PI * 1.5) * r * 1.6;
                double fx = hold ? at[0] : s[0] + Math.cos(an) * dist - Math.sin(an) * bend, fy = hold ? at[1] : s[1] + Math.sin(an) * dist + Math.cos(an) * bend;
                if (!miss && fx > x0 - r && fx < x1 + r && fy > y0 - r && fy < y1 + r) {
                    for (int j = 3; j > 0 && !hold; j--) { double f2 = f + j * .035, d2 = f2 * Math.max(x1 - x0, y1 - y0) * .8, b2 = Math.sin(f2 * Math.PI * 1.5) * r * 1.6; oval(s[0] + Math.cos(an) * d2 - Math.sin(an) * b2, s[1] + Math.sin(an) * d2 + Math.cos(an) * b2, r * (.6 - j * .12), r * (.6 - j * .12), argb(.35 * k, c)); }
                    oval(fx, fy, r * .8, r * .8, argb(1, mix(c, 0, .55))); shape(fx, fy, r * .62, dir, argb(1, c)); shape(fx, fy, r * .34, dir, 0xFFFFFFFF);
                    shine(fx, fy, r * .8, r * .8, c, 1);
                    badge(n.kind(), fx + (n.kind().avoid() ? 0 : r * .6), fy - (n.kind().avoid() ? 0 : r * .6), r * (n.kind().avoid() ? .7 : .36), 1);
                }
                text(Tutorial.key(n.lane(), lanes), s[0], s[1] + r * 1.4, .9, argb(k, 0xFFFFFF));
            }
        }
        if (mine) meter(x1 - 30, y0 + 20);
        said((x0 + x1) / 2, y1 - 26, 1.4);
    }
    /** Darkness behind the notes, without hard edges. */
    private void soft(int top, int bottom, double k) {
        double a = Math.min(1, Config.now.cover * k), e = Math.min(40, (x1 - x0) * .14), f = Math.min(24, (y1 - y0) * .1);
        double[] X = {x0, x0 + e, x1 - e, x1}, Y = {y0, y0 + f, y1 - f, y1};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) quad(X[i], Y[j], shade(i, j, a, top, bottom), X[i + 1], Y[j], shade(i + 1, j, a, top, bottom), X[i + 1], Y[j + 1], shade(i + 1, j + 1, a, top, bottom), X[i], Y[j + 1], shade(i, j + 1, a, top, bottom));
    }
    private static int shade(int i, int j, double a, int top, int bottom) { return argb(i == 0 || i == 3 || j == 0 || j == 3 ? 0 : a, j < 2 ? top : bottom); }
    /** left = square, down = cross, up = triangle, right = circle, middle = diamond */
    private void shape(double x, double y, double r, int dir, int c) {
        switch (dir) {
            case 0 -> rect(x - r * .8, y - r * .8, x + r * .8, y + r * .8, c);
            case 1 -> { line(x - r * .8, y - r * .8, x + r * .8, y + r * .8, r * .5, c); line(x + r * .8, y - r * .8, x - r * .8, y + r * .8, r * .5, c); }
            case 2 -> tri(x, y - r, x + r, y + r * .75, x - r, y + r * .75, c);
            case 3 -> oval(x, y, r * .9, r * .9, c);
            default -> quad(x, y - r, x + r, y, x, y + r, x - r, y, c);
        }
    }

    // ---------------------------------------------------------------- Ring

    private void ring() {
        double cy = (y0 + y1) / 2, R = Math.min(x1 - x0, y1 - y0) * .41, r = R * (lanes > 6 ? .13 : .16);
        cx = (x0 + x1) / 2;
        oval(cx, cy, R + r * 1.5, R + r * 1.5, argb(.45 + Config.now.cover * .5, 0x15102B), argb(.5 + Config.now.cover * .5, 0x05040A));
        circle(cx, cy, R, 1.5, 0xB0FFFFFF); circle(cx, cy, R * (.16 + .03 * pulse()), 1.5, 0x60FFFFFF);
        for (int l = 0; l < lanes; l++) {
            double a = angle(l), bx = cx + Math.cos(a) * R, by = cy + Math.sin(a) * R, q = age(l);
            line(cx + Math.cos(a) * R * .2, cy + Math.sin(a) * R * .2, bx, by, 1, 0x30FFFFFF);
            oval(bx, by, r * .45, r * .45, argb(pressed(l) ? 1 : .8, pressed(l) ? color(l) : 0xFFFFFF));
            circle(bx, by, r * 1.15, 2, argb(.7, color(l)));
            if (q < .3 || p.run.held(l)) { double k = p.run.held(l) ? .7 : 1 - q / .3; circle(bx, by, r * (2.2 - k), 4 * k, argb(k, color(l))); for (int i = 0; i < 6; i++) { double an = i * Math.PI / 3 + a; line(bx + Math.cos(an) * r * (2.4 - k), by + Math.sin(an) * r * (2.4 - k), bx + Math.cos(an) * r * (3 - k), by + Math.sin(an) * r * (3 - k), 2.5 * k, argb(k, 0xFFFFFF)); } }
            if (keys) label(l, cx + Math.cos(a) * (R + r * 2), cy + Math.sin(a) * (R + r * 2), .9);
        }
        double ahead = .7;
        int from = first(12000), to = last(show * ahead);
        for (int i = to - 1; i >= from; i--) {
            Note n = notes.get(i);
            if (skip(i, n)) continue;
            boolean hold = p.run.holds(i), miss = p.run.missed(i);
            if (hit(i) && !hold) continue;
            double q = hold ? 0 : d(n) / ahead, a = angle(n.lane()), k = miss ? Math.max(0, 1 - (t - n.time() - 165) / 200) : 1;
            if (k <= 0 || q < -.35) continue;
            // it grows in the middle first, then flies
            double f = Math.min(1.2, (1 - q) / .75 - .333), grow = Math.min(1, (1 - q) * 4), at = R * (.2 + .8 * Math.max(0, f)), x = cx + Math.cos(a) * at, y = cy + Math.sin(a) * at;
            int c = miss ? 0x55525F : tone(n);
            if (echo(i)) { circle(x, y, r * grow, 2, argb(k, c)); continue; }
            boolean twin = !p.run.pairs() && (i > 0 && notes.get(i - 1).time() == n.time() || i + 1 < notes.size() && notes.get(i + 1).time() == n.time());
            if (n.length() > 0) { double qe = (n.end() - t) / show / ahead, fe = Math.max(0, Math.min(1, (1 - qe) / .75 - .333)), ea = R * (.2 + .8 * fe), ex = cx + Math.cos(a) * ea, ey = cy + Math.sin(a) * ea; line(ex, ey, x, y, r * 1.7, argb(k, c)); line(ex, ey, x, y, r * .9, argb(k, 0x15102B)); oval(ex, ey, r * .85, r * .85, argb(k, c)); }
            if (twin) circle(x, y, r * grow * 1.15, 2, argb(k, Highway.GOLD));
            circle(x, y, r * grow * .8, r * .42 * grow, argb(k, c)); circle(x, y, r * grow, 1.5, argb(k, 0xFFFFFF)); oval(x, y, r * .22 * grow, r * .22 * grow, argb(k, 0xFFFFFF));
            if (!miss) shine(x, y, r * grow, r * grow, c, k);
            badge(n.kind(), x, y, r * .62 * grow, k);
        }
        for (int l = 0; l < lanes; l++) spark(l, cx + Math.cos(angle(l)) * R, cy + Math.sin(angle(l)) * R, r * 1.5);
        if (boost) { Glow.begin(g); Glow.ring(cx, cy, R, R, 22 + 12 * pulse(), Overdrive.GOLD, .8); Glow.end(); edges = new double[8][]; for (int i = 0; i < 8; i++) { double a = i * Math.PI / 4, b = a + Math.PI / 4; edges[i] = new double[]{cx + Math.cos(a) * R, cy + Math.sin(a) * R, cx + Math.cos(b) * R, cy + Math.sin(b) * R}; } }
        if (mine) meter(cx + R + r, cy + R * .8);
        said(cx, cy - 6, 1.3);
    }
    /** Four lanes sit where their arrows point; more go round evenly, starting at the left. */
    private double angle(int lane) { return lanes == 4 ? new double[]{Math.PI, Math.PI / 2, -Math.PI / 2, 0}[lane] : Math.PI - (lane + .5) * 2 * Math.PI / lanes + Math.PI / 2; }

    // ---------------------------------------------------------------- Orbit

    private void orbit() {
        if (p.scene != null) {
            p.scene.draw(g, p, t, x0, y0, x1, y1);
            if (mine) p.scene.filters(g, t);
            if (mine) meter(x1 - 46, y0 + 26);
            if (keys && mine || t < 0) text(Session.mode.equals("battle") && p == Session.me ? "press the key above each tile" : "press any key when a planet lands on a tile", (x0 + x1) / 2, y1 - 14, 1, 0xFFFFFFFF);
            said((x0 + x1) / 2, y0 + (y1 - y0) * .16, 1.5);
            return;
        }
        Orbit o = Orbit.of(song, p.part);
        double u = Math.max(20, Math.min(50, Math.min(x1 - x0, y1 - y0) * .17)), ms = 60000 / song.bpmAt(t), ahead = show * 1.9;
        int i = o.on(t), b = Math.max(0, i - 1);
        double e = t < o.time[0] ? 1 : 1 - Math.exp(-(t - o.time[i]) / 140), mx = x0 + (x1 - x0) * .42, my = (y0 + y1) / 2;
        double camX = o.x[b] + (o.x[i] - o.x[b]) * e, camY = o.y[b] + (o.y[i] - o.y[b]) * e;
        soft(0x140F2B, 0x07060F, 1.1);
        int from = Math.max(0, i - 6), to = i;
        while (to + 1 < o.time.length && to - i < 34 && o.time[to + 1] < t + ahead) to++;
        double[] X = new double[to - from + 2], Y = new double[X.length], A = new double[X.length];
        for (int k = from; k < from + X.length && k < o.time.length; k++) {
            double a = k < i ? 1 - (t - o.time[k + 1]) / (ms * 2.5) : Math.min(1, (t + ahead - o.time[k]) / (ahead * .3));
            X[k - from] = mx + (o.x[k] - camX) * u; Y[k - from] = my + (o.y[k] - camY) * u + (k < i ? (1 - Math.max(0, a)) * 26 : 0);
            A[k - from] = Math.max(0, Math.min(1, a));
        }
        for (int pass = 0; pass < 2; pass++) for (int k = to; k >= from; k--) { // the edge first, then the tiles
            double x = X[k - from], y = Y[k - from], a = A[k - from], w = u * (pass == 0 ? .62 : .5);
            if (a <= .02 || x < x0 - u || x > x1 + u || y < y0 - u || y > y1 + u) continue;
            int at = o.note[k], c = pass == 0 ? 0x0D0A18 : 0xEDE6F6;
            if (pass == 1 && at >= 0) { Note n = notes.get(at); c = p.run.missed(at) ? 0x84303E : hit(at) ? mix(tone(n), 0xFFFFFF, .1) : mix(0xEDE6F6, tone(n), n.kind() == Kind.NORMAL ? .34 : .75); }
            double in = o.in[k];
            if (k > 0) line(x, y, x - Math.cos(in) * u * .5, y - Math.sin(in) * u * .5, w, argb(a, c));
            if (k + 1 < o.time.length) line(x, y, x + Math.cos(o.in[k + 1]) * u * .5, y + Math.sin(o.in[k + 1]) * u * .5, w, argb(a, c));
            oval(x, y, w / 2, w / 2, argb(a, c));
            if (pass == 0) continue;
            for (int h = -1; h <= 1; h += 2) if (k > 0) line(x - Math.cos(in) * u * .5 + Math.sin(in) * h * w * .4, y - Math.sin(in) * u * .5 - Math.cos(in) * h * w * .4, x - Math.cos(in) * u * .5 + Math.sin(in) * h * w * .15, y - Math.sin(in) * u * .5 - Math.cos(in) * h * w * .15, 1.4, argb(a * .35, 0x2A2040));
            if (k > 0 && k + 1 < o.time.length && Math.signum(o.turn[k]) != Math.signum(o.turn[k - 1])) { arc(x, y, u * .14, u * .14, u * .06, .4, 5, argb(a, 0x7A3BE0)); tri(x + u * .22, y + u * .02, x + u * .06, y + u * .02, x + u * .14, y + u * .15, argb(a, 0x7A3BE0)); }
            if (at < 0) continue;
            Note n = notes.get(at);
            if (n.length() > 0) { circle(x, y, u * .36, 2.4, argb(a * .9, Highway.GOLD)); if (p.run.holds(at)) arc(x, y, u * .36, u * .36, 4, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * Math.max(0, Math.min(1, (t - n.time()) / n.length())), argb(1, 0xFFFFFF)); }
            if (!hit(at)) badge(n.kind(), x, y, u * .2, a);
            if (hit(at)) shine(x, y, u * .5, u * .5, tone(n), a * .8);
            if (Session.mode.equals("battle") && p == Session.me && k > i) text(Tutorial.key(n.lane(), lanes), x, y - u * .52, .8, argb(a, 0xFFFFFF));
        }
        int near = first(300), till = last(show);
        for (int k = near; k < till; k++) { Note n = notes.get(k); if (o.tile[k] >= 0 || !p.run.waiting(k)) continue; int q = o.on(n.time()); double a = o.angle(n.time(), ms); badge(n.kind(), mx + (o.x[q] + Math.cos(a) - camX) * u, my + (o.y[q] + Math.sin(a) - camY) * u, u * .17, Math.min(1, (1 - (n.time() - t) / show) * 2)); }
        double px = mx + (o.x[i] - camX) * u, py = my + (o.y[i] - camY) * u, an = o.angle(t, ms), qx = px + Math.cos(an) * u, qy = py + Math.sin(an) * u, r = u * .23;
        circle(px, py, u, 1.2, argb(.28, 0xFFFFFF));
        int[] fire = {0xFF6A1E, 0xFFD27A}, ice = {0x2C9BFF, 0xB8F0FF}, still = i % 2 == 0 ? fire : ice, moving = i % 2 == 0 ? ice : fire;
        Glow.begin(g);
        for (int k = 22; k > 0; k--) { // tails
            double at = t - k * 11;
            int j = o.on(at);
            double f = 1 - k / 23.0, a = o.angle(at, ms);
            Glow.spot(mx + (o.x[j] + Math.cos(a) - camX) * u, my + (o.y[j] + Math.sin(a) - camY) * u, r * (.5 + 1.1 * f), (j % 2 == 0 ? ice : fire)[0], .5 * f);
        }
        Glow.spot(px, py, r * 2.6, still[0], .7); Glow.spot(qx, qy, r * 2.6, moving[0], .8);
        Glow.end();
        for (int k = 0; k < 2; k++) { double x = k == 0 ? px : qx, y = k == 0 ? py : qy; int[] c = k == 0 ? still : moving; oval(x, y, r, r, argb(1, c[1]), argb(1, c[0])); oval(x - r * .3, y - r * .35, r * .3, r * .24, 0xB0FFFFFF); }
        for (int l = 0; l < lanes; l++) spark(l, px, py, u * .55);
        if (boost) { Glow.begin(g); Glow.ring(px, py, u, u, 14 + 8 * pulse(), Overdrive.GOLD, .8); Glow.end(); double[][] q = new double[6][]; for (int k = 0; k < 6; k++) { double a = k * Math.PI / 3 + t / 500, z = a + Math.PI / 3; q[k] = new double[]{px + Math.cos(a) * u, py + Math.sin(a) * u, px + Math.cos(z) * u, py + Math.sin(z) * u}; } edges = q; }
        if (mine) meter(x1 - 46, y0 + 26);
        if (keys || t < 0) text(Session.mode.equals("battle") && p == Session.me ? "press the key above each tile" : "press any key when a planet lands on a tile", (x0 + x1) / 2, y1 - 14, 1, 0xFFFFFFFF);
        said((x0 + x1) / 2, y0 + (y1 - y0) * .13, 1.6);
    }
}
