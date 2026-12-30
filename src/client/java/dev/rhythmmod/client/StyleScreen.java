package dev.rhythmmod.client;

import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Song;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Pick what kind of rhythm game it is, and watch it before you choose. */
public class StyleScreen extends Screen {
    private final Screen from;
    private Song song;
    private Session.Player p;
    private long began;
    private String was = "";
    StyleScreen(Screen from) { super(Component.literal("Game styles")); this.from = from; }

    /** Somebody who never misses plays the first built-in song, over and over. */
    private void again() {
        for (Library.Entry e : Library.all()) if (e.folder() == null && (song == null || e.song().title.equals("Block Battle"))) song = e.song();
        if (song == null) song = Tutorial.entry().song();
        Chart c = song.charts.get("hard");
        if (c == null) c = song.charts.values().iterator().next();
        was = Config.now.style;
        String twist = was.equals("live") ? "two" : was.equals("rails") ? "rails" : "";
        if (!twist.isEmpty()) { song = dev.rhythmmod.song.Twists.apply(song, java.util.Set.of(twist), true); c = song.charts.get(song.charts.containsKey("hard") ? "hard" : song.charts.keySet().iterator().next()); }
        Part x = c.parts.values().iterator().next();
        p = Auto.of(x);
        // straight to where it gets busy
        began = System.nanoTime() - (long) ((x.notes.get(0).time() - 1500) * 1e6);
    }

    private int side() { return Math.min(82, width / 6) * 2 + 21; }
    @Override protected void init() {
        if (p == null || !was.equals(Config.now.style)) again();
        Styles.Style[] all = Styles.Style.values();
        int w = Math.min(82, width / 6), rows = (all.length + 1) / 2, h = Math.min(20, (height - 42) / rows), at = 0;
        for (Styles.Style s : all) { addRenderableWidget(new Ui.Flat(8 + at / rows * (w + 3), 30 + at % rows * h, w, h - 2, s.name, () -> { Config.now.style = s.id; Config.save(); rebuildWidgets(); }).accent(Highway.PINK).on(Config.now.style.equals(s.id))); at++; }
        if (Config.now.style.equals("rails")) {
            addRenderableWidget(new Ui.Pick(side(), height - 25, 128, "Aim speed", () -> Math.round(Config.now.aimSpeed * 100) + "%", d -> Config.now.aimSpeed = Math.max(.3, Math.min(3, Math.round(Config.now.aimSpeed * 10 + d) / 10.0))).tip("How far the sight moves when you do"));
            addRenderableWidget(new Ui.Pick(side() + 134, height - 25, 120, "Aim help", () -> new String[]{"Little", "Normal", "Lots"}[Config.now.aimHelp], d -> Config.now.aimHelp = Ui.wrap(Config.now.aimHelp + d, 3)).tip("Lots: pointing roughly at a lamp is enough. Little: right at it"));
        }
        addRenderableWidget(new Ui.Flat(width - 108, height - 26, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    @Override public void onClose() { minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.back(g, width, height);
        g.drawString(font, "Game styles", 8, 12, Ui.TEXT, false);
        Styles.Style s = Styles.now();
        int x = side() - 2, w = width - x - 8, h = height - 90;
        Ui.panel(g, x, 30, w, h);
        double t = (System.nanoTime() - began) / 1e6;
        if (t > p.run.notes.get(p.run.notes.size() - 1).time() + 1500) { again(); t = (System.nanoTime() - began) / 1e6; }
        Auto.play(p, t);
        g.enableScissor(x + 1, 31, x + w - 1, 29 + h);
        PlayScreen.board(g, s, p, song, t, 1, 1, x + 4, 34, x + w - 4, 26 + h, true);
        g.disableScissor();
        int y = height - 54;
        for (var l : font.split(Component.literal(s.tip), w - 4)) { g.drawString(font, l, x + 2, y, Ui.TEXT, false); y += 10; }
        if (!s.id.equals("rails")) g.drawString(font, "Overdrive: press " + Pad.boostName() + " when the meter is half full", x + 2, height - 20, 0xFF7F79A3, false);
    }
}
