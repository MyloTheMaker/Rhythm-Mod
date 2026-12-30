package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Part;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Weeks: pick one, pick how hard, and play it from the first song to the last. The weeks of FNF mods end up here by themselves. */
public class WeekScreen extends Screen implements Pad.Spots {
    private record Wk(String pack, List<Library.Entry> songs) {}
    /** what the ones that come with the mod say about themselves */
    private static final Map<String, Object[]> OURS = Map.of(
        "Week 1: Soundcheck", new Object[]{"The show is tonight and nobody else turned up. Learn the special notes as you go", Highway.CYAN},
        "Week 2: System Failure", new Object[]{"The screen is on. It isn't plugged in", Highway.RED},
        "Week 3: Lights Out", new Object[]{"The whole street lost its power. Keep playing and you can see", 0xFFB347},
        "Week 4: Out of Orbit", new Object[]{"Two planets in a shoebox. They walk, you press when a foot comes down", 0xFF7A4A},
        "Week 5: Last Train", new Object[]{"All the signals are out, and somebody has to sit on the front. Aim, and shoot on the beat", 0x5CFF8A},
        "Week 6: Last Quarter", new Object[]{"The arcade closes tomorrow. Three old machines, one bag of coins", 0xFFC93A});
    private static String chosen = "", diff = "normal";
    private final Screen from;
    private List<Wk> weeks = List.of();
    private int seen = -1, scroll;
    private double slide;

    WeekScreen(Screen from) { super(Component.literal("Weeks")); this.from = from; Library.check(); }

    private void load() {
        if (seen == Library.version) return;
        seen = Library.version;
        Map<String, List<Library.Entry>> m = new LinkedHashMap<>();
        for (Library.Entry e : Library.all()) if (!e.song().pack.isBlank()) m.computeIfAbsent(e.song().pack, k -> new ArrayList<>()).add(e);
        List<Wk> l = new ArrayList<>();
        // a pack with a hundred songs is a collection, not a week
        m.forEach((k, v) -> { if (v.size() > 1 && v.size() <= 30 || v.size() == 1 && v.get(0).song().source.contains("Funkin")) l.add(new Wk(k, Week.of(k))); });
        l.sort(java.util.Comparator.comparing((Wk w) -> w.songs.get(0).folder() != null).thenComparing(Wk::pack, String.CASE_INSENSITIVE_ORDER));
        weeks = l;
        if (minecraft != null) rebuildWidgets();
    }
    private int at() { for (int i = 0; i < weeks.size(); i++) if (weeks.get(i).pack.equals(chosen)) return i; return 0; }
    private Wk week() { return weeks.isEmpty() ? null : weeks.get(at()); }
    static int colorOf(String pack) { Object[] o = OURS.get(pack); return o != null ? (int) o[1] : Session.colorOf(pack); }
    private static int color(Wk w) { return colorOf(w.pack); }
    private static String about(Wk w) { Object[] o = OURS.get(w.pack); if (o != null) return (String) o[0]; return w.songs.size() + (w.songs.size() == 1 ? " song from " : " songs from ") + w.songs.get(0).song().source; }
    /** Every difficulty some song of the week has, in the order they come in. */
    private static List<String> diffs(Wk w) { java.util.LinkedHashSet<String> s = new java.util.LinkedHashSet<>(); for (Library.Entry e : w.songs) s.addAll(e.song().charts.keySet()); return List.copyOf(s); }
    private String diff() { List<String> l = diffs(week()); return l.contains(diff) ? diff : l.contains("normal") ? "normal" : l.get(0); }

    private int band() { return 44; }
    private int bandH() { return Math.max(70, height / 3); }
    private int listTop() { return band() + bandH() + 10; }
    private int listW() { return (int) (width * .42); }
    private static final int ROW = 22;
    @Override public List<int[]> spots() { List<int[]> l = new ArrayList<>(); for (int i = 0; i < weeks.size(); i++) { int y = listTop() + i * ROW - scroll; if (y >= listTop() - 2 && y + ROW <= height - 6) l.add(new int[]{8, y, listW(), ROW}); } return l; }

    @Override protected void init() {
        load();
        Wk w = week();
        int x = listW() + 24, rw = width - x - 10;
        addRenderableWidget(new Ui.Flat(width - 66, 8, 58, 16, "Back", this::onClose));
        if (w == null) return;
        addRenderableWidget(new Ui.Pick(x + rw / 2, height - 54, rw / 2, "Level", this::diff, d -> { List<String> l = diffs(week()); diff = l.get(Ui.wrap(l.indexOf(diff()) + d, l.size())); }));
        addRenderableWidget(new Ui.Flat(x + rw / 2, height - 32, rw / 2, 24, "Play the week", this::play).accent(color(w)).on(true));
        addRenderableWidget(new Ui.Flat(x, height - 32, rw / 2 - 8, 24, "Story...", () -> { Preview.stop(); minecraft.setScreen(new StoryScreen(this, w.songs, color(w))); }).tip("Read or write what's said before and after each song"));
    }
    void play() { Wk w = week(); if (w != null) Week.story(w.songs, w.pack, diff()); }
    private void choose(int i) { if (weeks.isEmpty()) return; chosen = weeks.get(Ui.wrap(i, weeks.size())).pack; slide = 1; int y = at() * ROW, h = height - 6 - listTop(); if (y < scroll) scroll = y; if (y + ROW > scroll + h) scroll = y + ROW - h; rebuildWidgets(); }
    @Override public void tick() { load(); Wk w = week(); Preview.want(w == null ? null : w.songs.get(w.songs.size() - 1)); }
    @Override public boolean mouseClicked(double mx, double my, int b) {
        if (super.mouseClicked(mx, my, b)) return true;
        int i = (int) Math.floor((my - listTop() + scroll) / ROW);
        if (mx > 8 + listW() || my < listTop() || i < 0 || i >= weeks.size()) return false;
        choose(i);
        return true;
    }
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) { if (super.mouseScrolled(mx, my, dx, dy)) return true; choose(Math.max(0, Math.min(weeks.size() - 1, at() - (int) Math.signum(dy)))); return true; }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (!weeks.isEmpty()) switch (key) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> { choose(at() - 1); return true; }
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> { choose(at() + 1); return true; }
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> { List<String> l = diffs(week()); diff = l.get(Ui.wrap(l.indexOf(diff()) + (key == GLFW.GLFW_KEY_LEFT ? -1 : 1), l.size())); return true; }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> { play(); return true; }
            default -> { }
        }
        return super.keyPressed(key, scan, mods);
    }
    @Override public void onClose() { Preview.stop(); if (from == null && Stagehand.here) { Stagehand.leave(); return; } minecraft.setScreen(from == null ? new HomeScreen(null) : from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onFilesDrop(List<java.nio.file.Path> files) { Library.add(files); }

    /** An instrument, big, nodding along. */
    private void instrument(GuiGraphics g, String id, double x, double y, double size, boolean turned, double t) {
        if (!RhythmMod.INSTRUMENTS.containsKey(id)) id = "microphone";
        g.pose().pushPose();
        g.pose().translate(x, y - 5 * Math.abs(Math.sin(t * Math.PI)), 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees((float) ((turned ? -1 : 1) * 7 * Math.sin(t * Math.PI))));
        g.pose().scale((float) (size / 16), (float) (size / 16), 1);
        g.renderItem(new ItemStack(RhythmMod.INSTRUMENTS.get(id)), -8, -8);
        g.pose().popPose();
    }
    private static String of(Library.Entry e, String part, int other) { Chart c = e.song().charts.values().iterator().next(); Part p = c.parts.get(part); if (p == null) { List<Part> l = List.copyOf(c.parts.values()); p = l.get(Math.min(other, l.size() - 1)); } return p.instrument; }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.pose().pushPose(); g.pose().translate(10, 9, 0); g.pose().scale(1.8f, 1.8f, 1); g.drawString(font, "Weeks", 0, 0, Ui.TEXT, true); g.pose().popPose();
        Wk w = week();
        if (w == null) { g.drawCenteredString(font, Library.busy > 0 ? "Loading..." : "No weeks yet", width / 2, height / 2, Ui.SOFT); return; }
        slide *= .84;
        double t = System.nanoTime() / 1e9 * w.songs.get(0).song().bpmAt(0) / 60;
        int c = color(w), y0 = band(), h = bandH(), x = listW() + 24, rw = width - x - 10;
        Library.Entry first = w.songs.get(0);
        // the poster
        Styles pen = Styles.pen(g);
        pen.quad(0, y0, 0xFF000000 | Highway.tint(c, .55f), width, y0, 0xFF000000 | Highway.tint(c, .95f), width, y0 + h, 0xFF000000 | Highway.tint(c, .5f), 0, y0 + h, 0xFF000000 | Highway.tint(c, .2f));
        for (int i = 0; i < 9; i++) { double q = ((i / 9.0 + t * .012) % 1) * (width + 120) - 60; pen.quad(q, y0, q + 26, y0, q - 14, y0 + h, q - 40, y0 + h, 0x14FFFFFF); }
        g.flush();
        double pulse = Math.exp(-(t % 1) * 4);
        Glow.begin(g); Glow.spot(width * .24, y0 + h * .55, h * (.7 + .06 * pulse), 0xFFFFFF, .3); Glow.spot(width * .76, y0 + h * .55, h * (.7 + .06 * pulse), 0xFFFFFF, .3); Glow.end();
        instrument(g, of(first, "opponent", 1), width * .24 - slide * 60, y0 + h * .56, h * .72, false, t);
        instrument(g, of(first, "player", 0), width * .76 + slide * 60, y0 + h * .56, h * .72, true, t);
        String name = w.pack.contains(": ") ? w.pack.substring(w.pack.indexOf(": ") + 2) : w.pack;
        double size = Math.min(2.6, width * .42 / Math.max(1, font.width(name)));
        Overdrive.big(g, name, width / 2.0, y0 + h * .42, size * (1 + .02 * pulse), 0xFFFFFFFF, Highway.tint(c, .22f));
        var lines = font.split(Component.literal(about(w)), (int) (width * .4));
        for (int i = 0; i < Math.min(3, lines.size()); i++) g.drawCenteredString(font, lines.get(i), width / 2, (int) (y0 + h * .42 + 9 * size) + i * 11, 0xFFFFFFFF);
        g.fill(0, y0 - 1, width, y0 + 1, 0xFF000000 | c); g.fill(0, y0 + h - 1, width, y0 + h + 1, 0xFF000000 | c);
        // your best
        Scores.Best b = Scores.of(Scores.week(w.pack, diff()));
        String s = b == null ? "Not played yet" : "Best: " + String.format("%,d", b.score) + "   " + String.format(Locale.ROOT, "%.1f%%", b.acc * 100) + (b.missed == 0 ? "   Full combo!" : "");
        g.drawString(font, s, width - 78 - font.width(s), 12, b == null ? Ui.SOFT : 0xFF000000 | Highway.GOLD, false);
        // the list
        int top = listTop();
        g.enableScissor(8, top, 8 + listW(), height - 6);
        for (int i = 0; i < weeks.size(); i++) {
            Wk q = weeks.get(i);
            int y = top + i * ROW - scroll, k = color(q);
            boolean on = q == w, hot = mx > 8 && mx < 8 + listW() && my >= y && my < y + ROW - 2 && my > top;
            g.fill(8, y, 8 + listW(), y + ROW - 2, on ? 0xFF000000 | Highway.tint(k, .45f) : hot ? 0xFF2C2748 : 0xC01B1830);
            g.fill(8, y, 11, y + ROW - 2, 0xFF000000 | k);
            Scores.Best best = Scores.of(Scores.week(q.pack, diffs(q).contains(diff) ? diff : diffs(q).contains("normal") ? "normal" : diffs(q).get(0)));
            if (best != null) g.drawString(font, best.missed == 0 ? "FC" : "Done", 2 + listW() - font.width(best.missed == 0 ? "FC" : "Done"), y + 6, 0xFF000000 | Highway.GOLD, false);
            g.drawString(font, Ui.fit(q.pack, listW() - 46), 18, y + 6, on ? 0xFFFFFFFF : Ui.TEXT, false);
        }
        g.disableScissor();
        // what's in it
        g.drawString(font, "Songs", x, top, 0xFF000000 | c, false);
        int fit = (height - 40 - top - 14) / 13;
        for (int i = 0; i < w.songs.size() && i < fit; i++) { boolean rest = i == fit - 1 && w.songs.size() > fit; g.drawString(font, Ui.fit(rest ? "and " + (w.songs.size() - i) + " more" : w.songs.get(i).song().title, rw / 2 - 8), x, top + 14 + i * 13, Ui.TEXT, false); }
        g.drawString(font, Ui.fit("Every song picks the instruments", rw / 2), x + rw / 2, top, 0xFF7F79A3, false);
        if (Pad.active() && Pad.there()) g.drawString(font, Pad.button(Pad.Y) + " plays the week", x + rw / 2, top + 13, Ui.SOFT, false);
    }
}
