package dev.rhythmmod.client;

import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Song;
import dev.rhythmmod.song.Twists;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Watch a song play itself before you try it: with its music, its events, your twists and your style. */
public class PreviewScreen extends Screen {
    private final Screen from;
    private final Library.Entry entry;
    private final double rate;
    private final Set<String> twists;
    private final Song song;
    private String diff, part;
    private Session.Player p;
    private SongPlayer sound;
    private boolean paused, closed, dragging;
    private String problem = "";
    private Scene scene;

    PreviewScreen(Screen from, Library.Entry e, String diff, String part, double rate) {
        super(Component.literal("Preview"));
        this.from = from; entry = e; this.diff = diff; this.part = part; this.rate = rate;
        twists = Session.twists(e.song(), true);
        song = Twists.apply(e.song(), twists, true);
        Scene.Raw[] raw = {null};
        CompletableFuture.supplyAsync(() -> { if (!twists.contains("backwards") && Scene.wanted(e, song)) raw[0] = Scene.read(e); return Session.tracks(e, song, twists.contains("backwards")); }).whenComplete((l, err) -> net.minecraft.client.Minecraft.getInstance().execute(() -> {
            if (closed) { if (raw[0] != null) raw[0].close(); return; }
            if (raw[0] != null) { scene = new Scene(raw[0]); p.scene = scene; }
            if (err != null) problem = "The music can't be played";
            sound = new SongPlayer(l == null ? List.of() : l, Math.max(-500, song.previewAt() - 1500), rate);
            sound.play();
        }));
        again();
    }
    private void again() {
        Chart c = song.charts.get(diff);
        if (c == null) c = song.charts.values().iterator().next();
        p = Auto.of(c.parts.getOrDefault(part, c.parts.values().iterator().next()));
        part = p.part.id;
        p.twists = twists;
        p.scene = scene;
        p.run.update(now());
        p.run.combo = 0;
    }
    private double now() { return sound == null ? song.previewAt() - 1500 : sound.time(); }
    private void go(double t) { if (sound == null) return; sound.seek(Math.max(-500, Math.min(song.length - 500, t))); if (!paused) sound.play(); again(); }

    @Override protected void init() {
        List<String> ds = List.copyOf(song.charts.keySet());
        int y = height - 26, w = Math.min(180, (width - 250) / 2);
        addRenderableWidget(new Ui.Pick(8, y + 2, w, "Level", () -> diff, d -> { diff = ds.get(Ui.wrap(ds.indexOf(diff) + d, ds.size())); again(); }));
        addRenderableWidget(new Ui.Pick(14 + w, y + 2, w, "Part", () -> p.part.name, d -> { List<String> l = List.copyOf(song.charts.get(diff).parts.keySet()); part = l.get(Ui.wrap(l.indexOf(part) + d, l.size())); again(); }));
        addRenderableWidget(new Ui.Flat(width - 218, y, 60, 20, paused ? "Go on" : "Pause", this::pause));
        addRenderableWidget(new Ui.Flat(width - 154, y, 70, 20, "Play", () -> { String d = diff, q = part; onClose(); Session.playSolo(entry, d, q, Config.now.instrument, rate, false, null); }).accent(Highway.PINK).on(true));
        addRenderableWidget(new Ui.Flat(width - 80, y, 72, 20, "Back", this::onClose));
    }
    private void pause() { paused = !paused; if (sound != null) if (paused) sound.pause(); else sound.play(); rebuildWidgets(); }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_SPACE) { pause(); return true; }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) { go(now() + (key == GLFW.GLFW_KEY_LEFT ? -5000 : 5000)); return true; }
        return super.keyPressed(key, scan, mods);
    }
    private boolean bar(double my) { return my > height - 46 && my < height - 30; }
    @Override public boolean mouseClicked(double mx, double my, int b) { if (super.mouseClicked(mx, my, b)) return true; if (!bar(my)) return false; dragging = true; go((mx - 8) / (width - 16) * song.length); return true; }
    @Override public boolean mouseDragged(double mx, double my, int b, double dx, double dy) { if (dragging) { go((mx - 8) / (width - 16) * song.length); return true; } return super.mouseDragged(mx, my, b, dx, dy); }
    @Override public boolean mouseReleased(double mx, double my, int b) { dragging = false; return super.mouseReleased(mx, my, b); }
    @Override public void removed() { closed = true; if (sound != null) sound.close(); sound = null; if (scene != null) scene.close(); scene = null; }
    @Override public void onClose() { minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.back(g, width, height);
        double t = now();
        if (sound != null) sound.mix(x -> false);
        if (t > song.length + 300) { go(0); t = now(); }
        if (!paused) Auto.play(p, t);
        Show show = Show.at(song, t);
        Styles.Style look = show.style.isEmpty() ? Styles.now() : Styles.of(show.style);
        p.flip = twists.contains("flip") ? 1 - show.flip : show.flip;
        p.wave = Math.max(show.wobble, twists.contains("wobble") ? 1 : 0);
        int top = 28, bottom = height - 52;
        g.enableScissor(8, top, width - 8, bottom);
        show.back(g, width, height, java.util.Map.of(), java.util.Map.of(), song.beatAt(t));
        double at = t, speed = (song.charts.get(diff) == null ? 1 : song.charts.get(diff).speed) * Config.now.speed * show.speed, x0 = look.strip ? 8 : width * .2, x1 = look.strip ? width - 8 : width * .8;
        if (scene != null) PlayScreen.board(g, Styles.Style.ORBIT, p, song, at, speed, rate, 8, top, width - 8, bottom, true);
        else show.board(g, width / 2.0, (top + bottom) / 2.0, () -> PlayScreen.board(g, look, p, song, at, speed, rate, x0, top + 4, x1, bottom - 4, true));
        show.front(g, width, height);
        g.disableScissor();
        g.drawString(font, Ui.fit(song.title + (song.artist.isBlank() ? "" : " - " + song.artist), width - 160), 8, 12, Ui.TEXT, false);
        String s = sound == null ? "Loading the music..." : !problem.isEmpty() ? problem : clock(t) + " / " + clock(song.length);
        g.drawString(font, s, width - 8 - font.width(s), 12, Ui.SOFT, false);
        // where in the song, and how busy it is there
        int y = height - 42, w = width - 16, n = w / 4;
        g.fill(8, y - 2, width - 8, y + 10, 0xFF1B1830);
        int[] busy = new int[n];
        int most = 1;
        for (var q : p.part.notes) { int i = (int) (q.time() / song.length * n); if (i >= 0 && i < n) most = Math.max(most, ++busy[i]); }
        for (int i = 0; i < n; i++) { boolean past = i < t / song.length * n; g.fill(8 + i * 4, y + 9 - busy[i] * 9 / most, 8 + i * 4 + 3, y + 9, past ? 0xFF000000 | Highway.PINK : 0xFF5A5290); }
        for (var c : song.cues) if (!c.type().equals("kiai") && !c.type().equals("section")) { int q = 8 + (int) (c.time() / song.length * w); g.fill(q, y - 2, q + 1, y, 0xFF000000 | Highway.GOLD); }
        int q = 8 + (int) (Math.max(0, Math.min(1, t / song.length)) * w);
        g.fill(q - 1, y - 4, q + 1, y + 11, 0xFFFFFFFF);
    }
    private static String clock(double ms) { int s = (int) Math.max(0, ms / 1000); return s / 60 + String.format(":%02d", s % 60); }
}
