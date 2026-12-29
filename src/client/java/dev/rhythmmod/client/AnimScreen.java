package dev.rhythmmod.client;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Make a pose move: put the marker somewhere on the timeline, move the sliders, and that moment is kept. The body glides from one to the next. */
public class AnimScreen extends Screen {
    private static final String[] BONE_NAMES = {"Whole body", "Chest", "Head", "Right arm", "Left arm", "Right leg", "Left leg", "Instrument"}, EASE_NAMES = {"Smooth", "Straight", "Jump", "Bounce"};
    private static int bone = 3, idea;
    private static Map<String, float[]> copied;
    private final Screen from;
    private final String instrument;
    private int pose;
    private float at;
    private boolean playing;
    private long last;
    private double spin = 20;
    private String said = "";
    private Performers.P p;

    AnimScreen(Screen from, String instrument, int pose) { super(Component.literal("Animate")); this.from = from; this.instrument = instrument; this.pose = pose; }
    private PoseSet set() { return PoseSet.of(instrument); }
    private String id() { return PoseSet.POSES.get(pose); }
    private boolean beats() { return id().equals("idle"); }
    private PoseSet.Move move(boolean make) {
        PoseSet.Move m = set().moves.get(id());
        if (m == null && make) {
            m = new PoseSet.Move();
            Anim.Clip c = Anim.of(instrument).clips.get(id());
            m.length = beats() ? 4 : Math.max(.5f, c == null ? .5f : c.length);
            m.hold = beats() ? 0 : Math.min(.12f, m.length * .4f);
            set().moves.put(id(), m);
        }
        return m;
    }
    private float length() { PoseSet.Move m = move(false); if (m != null) return m.length; Anim.Clip c = Anim.of(instrument).clips.get(id()); return beats() ? 4 : Math.max(.5f, c == null ? .5f : c.length); }
    private PoseSet.Key key() { PoseSet.Move m = move(false); return m == null ? null : m.near(at); }
    /** The moment under the marker; makes one that looks the way it does right now. */
    private PoseSet.Key keyHere() {
        PoseSet.Move m = move(true);
        PoseSet.Key k = m.near(at);
        if (k != null) return k;
        if (m.keys.size() >= PoseSet.KEYS) { said = "That's the most moments one pose can have (" + PoseSet.KEYS + ")"; return null; }
        k = new PoseSet.Key();
        k.t = at;
        for (String b : PoseSet.BONES) { float[] f = new float[6]; m.at(b, at, beats(), f); k.bones.put(b, f); }
        if (m.keys.isEmpty() && at > .02f) { PoseSet.Key zero = new PoseSet.Key(); m.keys.add(zero); } // it has to start from somewhere
        m.keys.add(k);
        m.sort();
        return k;
    }
    private float[] mine() { float[] f = new float[6]; PoseSet.Move m = move(false); if (m != null) m.at(PoseSet.BONES.get(bone), at, beats(), f); return f; }
    private float[] plain() { return Performers.still(Anim.of(instrument), set().without(id()), id(), at).get(PoseSet.BONES.get(bone)); }

    private void show() { p = Performers.start(minecraft.player.getUUID(), instrument, 110, 4, set()); p.fixed = id(); p.fixedAt = at; }
    private void go(float t) { at = Math.max(0, Math.min(length(), t)); if (p != null) p.fixedAt = at; }

    @Override protected void init() {
        show();
        int w = Math.min(236, width / 2 - 14), x = 8, y = 26, h = 18;
        addRenderableWidget(new Ui.Pick(x, y, w, "Pose", () -> PoseScreen.POSE_NAMES[pose], d -> { pose = Ui.wrap(pose + d, PoseScreen.POSE_NAMES.length); at = 0; said = ""; rebuildWidgets(); }));
        addRenderableWidget(new Ui.Pick(x, y += h, w, "Move", () -> BONE_NAMES[bone], d -> { bone = Ui.wrap(bone + d, BONE_NAMES.length); }));
        y += h + 2;
        String[] n = {"Tip forward", "Turn", "Lean", "Sideways", "Up", "Back"};
        for (int i = 0; i < 6; i++) {
            int k = i;
            addRenderableWidget(new PoseScreen.Slide(x, y, w, n[i], i < 3 ? 180 : 14, () -> plain()[k] + mine()[k], v -> { playing = false; float base = plain()[k]; PoseSet.Key q = keyHere(); if (q != null) q.bones.computeIfAbsent(PoseSet.BONES.get(bone), z -> new float[6])[k] = v - base; }));
            y += 15;
        }
        y += 2;
        int bw = (w - 9) / 4;
        Object[][] b = {
            {"Copy", "Copy this moment", (Runnable) () -> { copied = new TreeMap<>(); for (String s : PoseSet.BONES) { float[] f = new float[6]; PoseSet.Move m = move(false); if (m != null) m.at(s, at, beats(), f); copied.put(s, f); } said = "Copied this moment"; }},
            {"Paste", "Put the copied moment at the marker", (Runnable) () -> { if (copied == null) { said = "Copy a moment first"; return; } PoseSet.Key k = keyHere(); if (k != null) { k.bones.clear(); copied.forEach((s, f) -> k.bones.put(s, f.clone())); } }},
            {"Flip", "Mirror this moment: left and right swap", (Runnable) this::flip},
            {"Delete", "Take away the moment at the marker", (Runnable) () -> { PoseSet.Key k = key(); if (k == null) said = "Put the marker on a moment first"; else { move(true).keys.remove(k); said = ""; } }},
            {"Ideas", "Start from a ready-made move. Press again for the next one: spin, jump, headbang, kick, wave, bow", (Runnable) this::idea},
            {"Share", "Copy the whole animation as text, to send to a friend or paste into another pose", (Runnable) this::share},
            {"Load", "Paste an animation somebody shared", (Runnable) this::load},
            {"Clear", "Back to the mod's own animation", (Runnable) () -> { set().moves.remove(id()); go(0); rebuildWidgets(); }}};
        for (int i = 0; i < 8; i++) { Runnable r = (Runnable) b[i][2]; addRenderableWidget(new Ui.Flat(x + i % 4 * (bw + 3), y + i / 4 * 18, bw, 16, (String) b[i][0], () -> { said = ""; r.run(); }).accent(i == 7 || i == 3 ? Highway.RED : i == 4 ? Highway.LIME : Highway.CYAN).tip((String) b[i][1])); }
        int rx = width / 2 + 6, rw = width - rx - 8, third = (rw - 8) / 3;
        addRenderableWidget(new Ui.Flat(rx, 8, third, 16, "Base: " + (move(false) != null && move(false).alone ? "Still" : "Mod's"), () -> { PoseSet.Move m = move(true); m.alone = !m.alone; rebuildWidgets(); }).tip("Mod's: your changes go on top of the mod's own move. Still: start from standing still and make all of it yourself."));
        addRenderableWidget(new Ui.Flat(rx + third + 4, 8, third, 16, "Next: " + ease(), () -> { PoseSet.Key k = key(); if (k == null) { said = "Put the marker on a moment first"; return; } k.ease = PoseSet.EASES.get(Ui.wrap(PoseSet.EASES.indexOf(k.ease) + 1, 4)); rebuildWidgets(); }).tip("How it gets from this moment to the next one: smooth, straight, all at once, or with a bounce"));
        addRenderableWidget(new Ui.Flat(rx + (third + 4) * 2, 8, third, 16, "Hold here", () -> { PoseSet.Move m = move(true); m.hold = at; said = "Long notes wait at this moment"; }).enabled(pose >= 1 && pose <= 5).tip("Long notes stop the animation here until you let go"));
        addRenderableWidget(new Ui.Flat(8, height - 26, 50, 18, playing ? "Stop" : "Play", this::play).accent(Highway.LIME).on(playing));
        addRenderableWidget(new Line(62, height - 26, width - 62 - 118, 18));
        addRenderableWidget(new Ui.Flat(width - 112, height - 26, 34, 18, "", () -> {}) { // how long it takes
            @Override public void onClick(double mx, double my) { size(mx < getX() + width / 2.0 ? -1 : 1); }
            @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) { if (!isMouseOver(mx, my)) return false; size(dy > 0 ? 1 : -1); return true; }
            @Override protected void renderWidget(GuiGraphics g, int mx, int my, float q) { setMessage(Component.literal(String.format(java.util.Locale.ROOT, beats() ? "%.0fb" : "%.1fs", length()))); super.renderWidget(g, mx, my, q); }
        }.tip("How long it takes. Click the right half for longer, the left half for shorter, or scroll."));
        addRenderableWidget(new Ui.Flat(width - 74, height - 26, 66, 18, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    private String ease() { PoseSet.Key k = key(); return EASE_NAMES[k == null ? 0 : Math.max(0, PoseSet.EASES.indexOf(k.ease))]; }
    private void size(int d) {
        PoseSet.Move m = move(true);
        float was = m.length;
        m.length = Math.max(beats() ? 1 : .2f, Math.min(beats() ? 16 : 8, Math.round((m.length + d * (beats() ? 1 : .1f)) * 10) / 10f));
        for (PoseSet.Key k : m.keys) k.t = Math.min(m.length, k.t * m.length / was);
        m.hold *= m.length / was;
        go(at);
    }
    private void play() { playing = !playing; last = System.nanoTime(); rebuildWidgets(); }

    private void flip() {
        PoseSet.Key k = keyHere();
        if (k == null) return;
        Map<String, float[]> o = new TreeMap<>();
        for (String b : PoseSet.BONES) {
            float[] f = k.bones.get(b.contains("right_") ? b.replace("right_", "left_") : b.replace("left_", "right_"));
            if (f != null) o.put(b, new float[]{f[0], -f[1], -f[2], -f[3], f[4], f[5]});
        }
        k.bones.clear();
        k.bones.putAll(o);
    }
    private void share() {
        PoseSet.Move m = move(false);
        if (m == null || !m.tidy()) { said = "There's nothing of yours here yet"; return; }
        int[] v = m.pack();
        ByteBuffer b = ByteBuffer.allocate(v.length * 4);
        for (int i : v) b.putInt(i);
        minecraft.keyboardHandler.setClipboard("RhythmMove:" + Base64.getEncoder().encodeToString(b.array()));
        said = "Copied. Paste it anywhere, or press Load in another pose.";
    }
    private void load() {
        String s = minecraft.keyboardHandler.getClipboard().trim();
        PoseSet.Move m = null;
        try {
            if (s.startsWith("RhythmMove:") && s.length() < 20000) { ByteBuffer b = ByteBuffer.wrap(Base64.getDecoder().decode(s.substring(11))); int[] v = new int[b.remaining() / 4]; for (int i = 0; i < v.length; i++) v[i] = b.getInt(); m = PoseSet.Move.unpack(v); }
        } catch (IllegalArgumentException ignored) {}
        if (m == null) { said = "Copy an animation first (its text starts with RhythmMove:)"; return; }
        set().moves.put(id(), m);
        go(0);
        rebuildWidgets();
    }

    /** Ready-made moves: length, then for each moment its time, how it goes on, and body part + six numbers. */
    private static final Object[][] IDEAS = {
        {"Spin", .8, new Object[]{0, "smooth"}, new Object[]{.8, "smooth", "root", 0, 360, 0, 0, 0, 0}},
        {"Jump", .7, new Object[]{0, "smooth"}, new Object[]{.12, "smooth", "root", 0, 0, 0, 0, -2, 0, "right_leg", -30, 0, 0, 0, 0, -2, "left_leg", -30, 0, 0, 0, 0, -2}, new Object[]{.35, "smooth", "root", 0, 0, 0, 0, 10, 0, "right_leg", 35, 0, 12, 0, 0, 0, "left_leg", 35, 0, -12, 0, 0, 0}, new Object[]{.6, "bounce"}},
        {"Headbang", .6, new Object[]{0, "smooth"}, new Object[]{.12, "smooth", "head", 45, 0, 0, 0, 0, 0, "body", 14, 0, 0, 0, 0, 0}, new Object[]{.3, "smooth", "head", -20, 0, 0, 0, 0, 0}, new Object[]{.45, "smooth", "head", 40, 0, 0, 0, 0, 0, "body", 10, 0, 0, 0, 0, 0}, new Object[]{.6, "smooth"}},
        {"Kick", .6, new Object[]{0, "smooth"}, new Object[]{.1, "smooth", "right_leg", 30, 0, 0, 0, 0, 0, "root", 6, 0, 0, 0, 0, 0}, new Object[]{.25, "bounce", "right_leg", -85, 0, 0, 0, 0, 0, "root", -14, 0, 0, 0, 0, 0}, new Object[]{.6, "smooth"}},
        {"Wave", 1.2, new Object[]{0, "smooth"}, new Object[]{.2, "smooth", "left_arm", -150, 0, 20, 0, 0, 0}, new Object[]{.4, "smooth", "left_arm", -150, 0, -25, 0, 0, 0}, new Object[]{.6, "smooth", "left_arm", -150, 0, 20, 0, 0, 0}, new Object[]{.8, "smooth", "left_arm", -150, 0, -25, 0, 0, 0}, new Object[]{1.2, "smooth"}},
        {"Bow", 1.6, new Object[]{0, "smooth"}, new Object[]{.5, "smooth", "body", 50, 0, 0, 0, 0, 0, "head", 20, 0, 0, 0, 0, 0}, new Object[]{1.1, "smooth", "body", 50, 0, 0, 0, 0, 0, "head", 20, 0, 0, 0, 0, 0}, new Object[]{1.6, "smooth"}}};
    private void idea() {
        Object[] o = IDEAS[idea++ % IDEAS.length];
        PoseSet.Move was = move(false), m = new PoseSet.Move();
        m.alone = was != null && was.alone;
        float k = beats() ? 2 : 1; // two beats to a second or so
        m.length = beats() ? (float) Math.ceil(((Number) o[1]).floatValue() * k) : ((Number) o[1]).floatValue();
        for (int i = 2; i < o.length; i++) {
            Object[] v = (Object[]) o[i];
            PoseSet.Key q = new PoseSet.Key();
            q.t = ((Number) v[0]).floatValue() * k;
            q.ease = (String) v[1];
            for (int j = 2; j < v.length; j += 7) { float[] f = new float[6]; for (int z = 0; z < 6; z++) f[z] = ((Number) v[j + 1 + z]).floatValue(); q.bones.put((String) v[j], f); }
            m.keys.add(q);
        }
        m.hold = m.keys.size() > 2 ? m.keys.get(m.keys.size() / 2).t : m.length / 2;
        set().moves.put(id(), m);
        said = o[0] + ". Press Ideas again for another one.";
        at = 0;
        playing = true;
        last = System.nanoTime();
        rebuildWidgets();
    }

    @Override public void tick() { if (minecraft.player != null && Performers.of(minecraft.player.getUUID()) != p) show(); }
    @Override public void removed() { PoseSet.save(); if (minecraft.player != null && !Session.on) Performers.stop(minecraft.player.getUUID()); }
    @Override public void onClose() { minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean keyPressed(int key, int scan, int mods) { if (key == GLFW.GLFW_KEY_SPACE) { play(); return true; } return super.keyPressed(key, scan, mods); }
    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (super.mouseDragged(mx, my, button, dx, dy)) return true;
        if (mx > width / 2.0 && my < height - 30) { spin += dx * 1.4; return true; }
        return false;
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        if (playing) { long now = System.nanoTime(); float t = at + (now - last) / 1e9f * (beats() ? 110 / 60f : 1); last = now; go(t % (length() + (beats() ? 0 : .35f)) ); if (t > length() + (beats() ? 0 : .35f)) go(0); else if (!beats() && t > length()) at = t; }
        Ui.back(g, width, height);
        g.drawString(font, "Animate", 8, 12, Ui.TEXT, false);
        int x = width / 2 + 6, w = width - x - 8;
        Ui.panel(g, x, 28, w, height - 60);
        PoseScreen.player(g, x, 28, w, height - 60, spin);
        PoseSet.Move m = move(false);
        String s = !said.isEmpty() ? said : m == null || m.keys.isEmpty() ? "Click on the line below, then move a slider" : "Drag here to turn. Space plays it.";
        List<net.minecraft.util.FormattedCharSequence> l = font.split(Component.literal(s), w - 8);
        for (int i = 0; i < l.size() && i < 2; i++) g.drawCenteredString(font, l.get(i), x + w / 2, height - 36 - (Math.min(2, l.size()) - i) * 10, said.isEmpty() ? Ui.SOFT : 0xFF000000 | Highway.LIME);
    }

    /** The timeline: click to put the marker, drag a moment to move it. */
    private final class Line extends AbstractWidget {
        private PoseSet.Key held;
        Line(int x, int y, int w, int h) { super(x, y, w, h, Component.literal("Timeline")); }
        private int px(float t) { return getX() + 5 + Math.round((width - 10) * t / length()); }
        private float time(double mx) { float grid = beats() ? .125f : .05f, t = (float) ((mx - getX() - 5) / (width - 10) * length()); return Math.max(0, Math.min(length(), Math.round(t / grid) * grid)); }
        @Override public void onClick(double mx, double my) {
            playing = false;
            held = null;
            PoseSet.Move m = move(false);
            if (m != null) for (PoseSet.Key k : m.keys) if (Math.abs(px(k.t) - mx) < 5 && (held == null || Math.abs(px(k.t) - mx) < Math.abs(px(held.t) - mx))) held = k;
            go(held != null ? held.t : time(mx));
            PoseSet.Key was = held;
            AnimScreen.this.rebuildWidgets();
            for (var c : AnimScreen.this.children()) if (c instanceof Line n) { n.held = was; AnimScreen.this.setFocused(n); }
            AnimScreen.this.setDragging(true);
        }
        @Override protected void onDrag(double mx, double my, double dx, double dy) {
            float t = time(mx);
            if (held != null) { PoseSet.Move m = move(true); PoseSet.Key other = m.near(t); if (other != null && other != held) return; held.t = t; m.sort(); }
            go(t);
        }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float p) {
            int y = getY(), h = height;
            g.fill(getX(), y, getX() + width, y + h, Ui.LINE);
            g.fill(getX() + 1, y + 1, getX() + width - 1, y + h - 1, 0xFF191630);
            float len = length(), step = beats() ? .5f : len > 3 ? .25f : .1f;
            for (int i = 0; i * step <= len + .001f; i++) g.fill(px(i * step), y + (i % (beats() ? 2 : 5) == 0 ? 3 : h - 5), px(i * step) + 1, y + h - 1, 0xFF3A3560);
            PoseSet.Move m = move(false);
            if (m != null) {
                if (pose >= 1 && pose <= 5) g.fill(px(m.hold), y + 1, px(m.hold) + 1, y + h - 1, 0xFF000000 | Highway.GOLD);
                for (PoseSet.Key k : m.keys) {
                    int x = px(k.t), c = 0xFF000000 | (Math.abs(k.t - at) < .02f ? Highway.PINK : Highway.CYAN);
                    for (int i = 0; i < 5; i++) g.fill(x - i, y + h / 2 - 4 + i, x + i + 1, y + h / 2 + 5 - i, c);
                }
            }
            int x = px(Math.min(at, len));
            g.fill(x, y - 3, x + 1, y + h + 1, 0xFFFFFFFF);
            g.fill(x - 2, y - 4, x + 3, y - 1, 0xFFFFFFFF);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput o) { defaultButtonNarrationText(o); }
    }
}
