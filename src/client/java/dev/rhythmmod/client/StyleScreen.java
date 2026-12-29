package dev.rhythmmod.client;

import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Run;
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
    StyleScreen(Screen from) { super(Component.literal("Game styles")); this.from = from; }

    /** Somebody who never misses plays the first built-in song, over and over. */
    private void again() {
        for (Library.Entry e : Library.all()) if (e.folder() == null && (song == null || e.song().title.equals("Block Battle"))) song = e.song();
        if (song == null) song = Tutorial.entry().song();
        Chart c = song.charts.get("hard");
        if (c == null) c = song.charts.values().iterator().next();
        Part x = c.parts.values().iterator().next();
        p = new Session.Player();
        p.part = x;
        p.run = new Run(x);
        p.me = true;
        p.lit = new long[x.lanes];
        p.down = new long[x.lanes];
        // straight to where it gets busy
        began = System.nanoTime() - (long) ((x.notes.get(0).time() - 1500) * 1e6);
    }

    @Override protected void init() {
        if (p == null) again();
        Styles.Style[] all = Styles.Style.values();
        int w = Math.min(120, width / 4), h = Math.min(20, (height - 62) / all.length), y = 30;
        for (Styles.Style s : all) { addRenderableWidget(new Ui.Flat(8, y, w, h - 2, s.name, () -> { Config.now.style = s.id; Config.save(); rebuildWidgets(); }).accent(Highway.PINK).on(Config.now.style.equals(s.id))); y += h; }
        addRenderableWidget(new Ui.Flat(width - 108, height - 26, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    @Override public void onClose() { minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.back(g, width, height);
        g.drawString(font, "Game styles", 8, 12, Ui.TEXT, false);
        Styles.Style s = Styles.now();
        int x = Math.min(120, width / 4) + 18, w = width - x - 8, h = height - 90;
        Ui.panel(g, x, 30, w, h);
        double t = (System.nanoTime() - began) / 1e6;
        if (t > p.run.notes.get(p.run.notes.size() - 1).time() + 1500) { again(); t = (System.nanoTime() - began) / 1e6; }
        long now = System.nanoTime();
        for (int l = 0; l < p.part.lanes; l++) if (p.down[l] != 0 && !p.run.held(l) && now - p.down[l] > 90_000_000L) p.down[l] = 0;
        for (int i = p.run.first(); i < p.run.notes.size() && p.run.notes.get(i).time() <= t; i++) { Note n = p.run.notes.get(i); if (!p.run.waiting(i)) continue; p.run.hit(i, Run.Judge.SICK); p.said = Run.Judge.SICK; p.saidAt = p.lit[n.lane()] = p.down[n.lane()] = now; }
        p.run.update(t);
        p.combo = p.run.combo;
        g.enableScissor(x + 1, 31, x + w - 1, 29 + h);
        PlayScreen.board(g, s, p, song, t, 1, 1, x + 4, 34, x + w - 4, 26 + h, true);
        g.disableScissor();
        int y = height - 54;
        for (var l : font.split(Component.literal(s.tip), w - 4)) { g.drawString(font, l, x + 2, y, Ui.TEXT, false); y += 10; }
        g.drawString(font, "Overdrive works in all of them: press Shift when the meter is half full", x + 2, height - 20, 0xFF7F79A3, false);
    }
}
