package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Make your own poses: pick an instrument, a pose and a body part, and move the sliders. Others see them when you play. */
public class PoseScreen extends Screen {
    static final String[] POSE_NAMES = {"Between notes", "Left", "Down", "Up", "Right", "Star (middle)", "Missed", "Won", "Lost"}, BONE_NAMES = {"Whole body", "Chest", "Head", "Right arm", "Left arm", "Right leg", "Left leg", "Instrument"},
        STYLE_NAMES = {"Classic", "Big", "Chill", "Rock", "Dance", "Cute", "Robot"};
    private static int pose = 1, bone = 3;
    private final Screen from;
    private String instrument = Config.now.instrument;
    private boolean moving;
    private long lastHit;
    private int beat;
    private double spin = 20;
    private Performers.P p;

    PoseScreen(Screen from) { super(Component.literal("Poses")); this.from = from; }
    private PoseSet set() { return PoseSet.of(instrument); }
    private String poseId() { return PoseSet.POSES.get(pose); }
    private String boneId() { return PoseSet.BONES.get(bone); }

    /** What the pose is without any changes of your own. */
    private float[] plain(String poseId, String boneId) {
        Anim a = Anim.of(instrument);
        PoseSet s = new PoseSet();
        s.style = set().style;
        Anim.Pose o = new Anim.Pose();
        if (a.clips.get("idle") != null) o.mix(a.clips.get("idle"), 0, 1, poseId.equals("idle") ? s : set(), "idle");
        Anim.Clip c = a.clips.get(poseId);
        if (c != null && !poseId.equals("idle")) o.mix(c, Performers.peak(poseId, c), 1, s, poseId);
        return o.get(boneId).clone();
    }

    private void show() {
        p = Performers.start(minecraft.player.getUUID(), instrument, 110, 4, set());
        p.fixed = moving ? null : poseId();
    }

    @Override protected void init() {
        show();
        int w = Math.min(230, width / 2 - 14), x = 8, y = 30, h = 18;
        List<String> ids = List.copyOf(RhythmMod.INSTRUMENTS.keySet());
        addRenderableWidget(new Ui.Pick(x, y, w, "Instrument", () -> new ItemStack(RhythmMod.INSTRUMENTS.get(instrument)).getHoverName().getString(), d -> { instrument = ids.get(Ui.wrap(ids.indexOf(instrument) + d, ids.size())); Config.now.instrument = instrument; rebuildWidgets(); }));
        addRenderableWidget(new Ui.Pick(x, y += h, w, "Style", () -> STYLE_NAMES[Math.max(0, PoseSet.STYLES.indexOf(set().style))], d -> { set().style = PoseSet.STYLES.get(Ui.wrap(PoseSet.STYLES.indexOf(set().style) + d, PoseSet.STYLES.size())); rebuildWidgets(); }).tip("How you move in general. Your own changes come on top."));
        addRenderableWidget(new Ui.Pick(x, y += h, w, "Pose", () -> POSE_NAMES[pose], d -> { pose = Ui.wrap(pose + d, POSE_NAMES.length); moving = false; rebuildWidgets(); }));
        addRenderableWidget(new Ui.Pick(x, y += h, w, "Move", () -> BONE_NAMES[bone], d -> { bone = Ui.wrap(bone + d, BONE_NAMES.length); rebuildWidgets(); }));
        y += h + 4;
        String[] n = {"Tip forward", "Turn", "Lean", "Sideways", "Up", "Back"};
        for (int i = 0; i < 6; i++) { int k = i; addRenderableWidget(new Slide(x, y, w, n[i], i < 3 ? 180 : 14, () -> plain(poseId(), boneId())[k] + mine(k), v -> { float[] f = set().change(poseId(), boneId(), true); f[k] = v - plain(poseId(), boneId())[k]; moving = false; p.fixed = poseId(); })); y += 16; }
        y += 3;
        int bw = (w - 4) / 2;
        addRenderableWidget(new Ui.Flat(x, y, bw, 16, "Copy to other side", this::mirror).tip("Left gets a mirror image of Right, or the other way round").enabled(pose == 1 || pose == 4));
        addRenderableWidget(new Ui.Flat(x + bw + 4, y, bw, 16, moving ? "Hold the pose" : "Try it out", () -> { moving = !moving; rebuildWidgets(); }).accent(Highway.LIME).on(moving)); y += 19;
        addRenderableWidget(new Ui.Flat(x, y, bw, 16, "Undo this pose", () -> { set().custom.remove(poseId()); rebuildWidgets(); }).accent(Highway.RED));
        addRenderableWidget(new Ui.Flat(x + bw + 4, y, bw, 16, "Undo all of them", () -> { set().custom.clear(); set().moves.clear(); set().style = "classic"; rebuildWidgets(); }).accent(Highway.RED).tip("Only for this instrument. Your animations go too.")); y += 19;
        addRenderableWidget(new Ui.Flat(width - 260, height - 28, 146, 20, "Animate it...", () -> minecraft.setScreen(new AnimScreen(this, instrument, pose))).accent(Highway.CYAN).on(true).tip("Make this pose move your own way, moment by moment"));
        if (y < height - 46) addRenderableWidget(new Ui.Flat(x, y, w, 16, "Use this style for every instrument", () -> PoseSet.everywhere(set().style)));
        addRenderableWidget(new Ui.Flat(width - 108, height - 28, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    private float mine(int k) { float[] f = set().change(poseId(), boneId(), false); return f == null ? 0 : f[k]; }

    private void mirror() {
        String a = poseId(), b = pose == 1 ? "right" : "left";
        for (String to : PoseSet.BONES) {
            String at = to.contains("right_") ? to.replace("right_", "left_") : to.replace("left_", "right_");
            float[] v = plain(a, at), c = set().change(a, at, false), base = plain(b, to), f = set().change(b, to, true);
            for (int i = 0; i < 6; i++) f[i] = (v[i] + (c == null ? 0 : c[i])) * (i == 1 || i == 2 || i == 3 ? -1 : 1) - base[i];
        }
        pose = pose == 1 ? 4 : 1;
        rebuildWidgets();
    }

    @Override public void tick() {
        if (minecraft.player == null) return;
        if (Performers.of(minecraft.player.getUUID()) != p) show();
        if (moving && System.nanoTime() - lastHit > 545_000_000L) { lastHit = System.nanoTime(); Performers.hit(minecraft.player.getUUID(), new int[]{0, 1, 2, 3, 0, 3, 1, 2}[beat++ % 8], false); }
    }
    @Override public void removed() { PoseSet.save(); Config.save(); if (minecraft.player != null && !Session.on) Performers.stop(minecraft.player.getUUID()); }
    @Override public void onClose() { minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (super.mouseDragged(mx, my, button, dx, dy)) return true;
        if (mx > width / 2.0) { spin += dx * 1.4; return true; }
        return false;
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.back(g, width, height);
        g.drawString(font, "Your poses", 8, 12, Ui.TEXT, false);
        int x = width / 2 + 6, w = width - x - 8;
        Ui.panel(g, x, 30, w, height - 66);
        player(g, x, 30, w, height - 66, spin);
        g.drawCenteredString(font, "Drag to turn", x + w / 2, height - 48, 0xFF7F79A3);
    }

    /** You, in a box, turned the way you like. */
    static void player(GuiGraphics g, int x, int y, int w, int h, double spin) {
        var e = net.minecraft.client.Minecraft.getInstance().player;
        if (e == null) return;
        float a = e.yBodyRot, a0 = e.yBodyRotO, yaw = e.getYRot(), yaw0 = e.yRotO, pitch = e.getXRot(), pitch0 = e.xRotO, hd = e.yHeadRot, hd0 = e.yHeadRotO, to = (float) (180 + spin);
        e.yBodyRot = e.yBodyRotO = to; e.setYRot(to); e.yRotO = to; e.setXRot(0); e.xRotO = 0; e.yHeadRot = e.yHeadRotO = to;
        float size = Math.min(h / 3.3f, w / 2.6f);
        Quaternionf q = new Quaternionf().rotateZ((float) Math.PI), tilt = new Quaternionf().rotateX(.12f);
        q.mul(tilt);
        g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        InventoryScreen.renderEntityInInventory(g, x + w / 2f, y + h / 2f, size, new Vector3f(0, e.getBbHeight() / 2 + .06f, 0), q, tilt, e);
        g.disableScissor();
        e.yBodyRot = a; e.yBodyRotO = a0; e.setYRot(yaw); e.yRotO = yaw0; e.setXRot(pitch); e.xRotO = pitch0; e.yHeadRot = hd; e.yHeadRotO = hd0;
    }

    /** A thin slider with its number. */
    static final class Slide extends AbstractWidget {
        private final int most;
        private final java.util.function.Supplier<Float> now;
        private final java.util.function.Consumer<Float> set;
        Slide(int x, int y, int w, String name, int most, java.util.function.Supplier<Float> now, java.util.function.Consumer<Float> set) { super(x, y, w, 14, Component.literal(name)); this.most = most; this.now = now; this.set = set; }
        private int from() { return getX() + 66; }
        private int span() { return width - 66 - 32; }
        private void at(double mx) { float v = (float) ((mx - from()) / span() * 2 - 1) * most; v = most > 50 ? Math.round(v) : Math.round(v * 4) / 4f; set.accept(Math.max(-most, Math.min(most, Math.abs(v) < most * .015f ? 0 : v))); }
        @Override public void onClick(double mx, double my) { if (mx >= from() - 4) at(mx); }
        @Override protected void onDrag(double mx, double my, double dx, double dy) { at(mx); }
        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) { if (!isMouseOver(mx, my)) return false; set.accept(Math.max(-most, Math.min(most, now.get() + (float) Math.signum(dy) * (most > 50 ? 2 : .25f)))); return true; }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float p) {
            var f = net.minecraft.client.Minecraft.getInstance().font;
            float v = now.get();
            int x = from(), w = span(), y = getY() + 6, k = x + (int) (w * Math.max(0, Math.min(1, (v / most + 1) / 2)));
            g.drawString(f, getMessage(), getX(), getY() + 3, Ui.SOFT, false);
            g.fill(x, y, x + w, y + 2, Ui.LINE);
            g.fill(Math.min(x + w / 2, k), y, Math.max(x + w / 2, k), y + 2, 0xFF000000 | Highway.CYAN);
            g.fill(k - 2, y - 4, k + 2, y + 6, isHoveredOrFocused() ? 0xFFFFFFFF : 0xFFC9C4E6);
            String s = most > 50 ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.1f", v);
            g.drawString(f, s, getX() + width - f.width(s), getY() + 3, Ui.TEXT, false);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput o) { defaultButtonNarrationText(o); }
    }
}
