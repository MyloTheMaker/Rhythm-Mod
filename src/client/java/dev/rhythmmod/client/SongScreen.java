package dev.rhythmmod.client;

import dev.rhythmmod.Msg;
import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Part;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** The song menu: pick one, set it up, play it alone or with others. Drop files onto it to import them. */
public class SongScreen extends Screen {
    private static final int ROW = 24;
    private static String chosen = "", part = "", search = "";
    private static double rate = 1;
    private static int scroll;

    private final BlockPos stage;
    /** picking a song for the group instead of playing */
    private final boolean forGroup;
    private EditBox box;
    private List<Library.Entry> list = List.of();
    private int seen = -1, left, top, bottom, listW, right, rightW;
    private String had = Library.newest;
    private long sure;

    public SongScreen(BlockPos stage, boolean forGroup) { super(Component.literal("Songs")); this.stage = stage; this.forGroup = forGroup; Library.check(); }

    private Library.Entry entry() { Library.Entry e = Library.get(chosen); return e != null ? e : list.isEmpty() ? null : list.get(0); }
    private List<String> diffs() { Library.Entry e = entry(); return e == null ? List.of() : List.copyOf(e.song().charts.keySet()); }
    private String diff() { List<String> d = diffs(); return d.isEmpty() ? "" : d.contains(Config.now.diff) ? Config.now.diff : d.get(Math.min(1, d.size() - 1)); }
    private Chart chart() { Library.Entry e = entry(); return e == null ? null : e.song().charts.get(diff()); }
    private Part part() { Chart c = chart(); return c == null ? null : c.parts.getOrDefault(part, c.parts.values().iterator().next()); }

    @Override protected void init() {
        left = 8; top = 32; bottom = height - 10;
        listW = Math.max(150, (int) (width * .46));
        right = left + listW + 10;
        rightW = width - right - 8;
        box = addRenderableWidget(new EditBox(font, left, 10, listW - 68, 16, Component.literal("Search")));
        box.setHint(Component.literal("Search songs"));
        box.setValue(search);
        box.setResponder(s -> { search = s; scroll = 0; seen = -1; });
        addRenderableWidget(new Ui.Flat(left + listW - 64, 10, 64, 16, "Import...", () -> Util.getPlatform().openFile(Library.inbox().toFile())).accent(Highway.LIME)
            .tip("Opens the import folder. Put songs in it and come back, or just drop files onto this window. FNF, Deltarune, osu!, StepMania, Clone Hero, Quaver, Malody, Beat Saber, MIDI, note block songs and any audio file."));
        int y = top + 46, h = 18;
        addRenderableWidget(new Ui.Pick(right, y, rightW, "Difficulty", this::diff, d -> { List<String> l = diffs(); if (!l.isEmpty()) { Config.now.diff = l.get(Ui.wrap(l.indexOf(diff()) + d, l.size())); Config.save(); } })); y += h;
        if (!forGroup) {
            addRenderableWidget(new Ui.Pick(right, y, rightW, "Play as", () -> { Part p = part(); return p == null ? "-" : p.name + " (" + p.notes.size() + ")"; }, d -> { Chart c = chart(); if (c != null) { List<String> l = List.copyOf(c.parts.keySet()); part = l.get(Ui.wrap(l.indexOf(part().id) + d, l.size())); suit(); } })
                .tip("Whose notes you play. The number is how many there are.")); y += h;
            addRenderableWidget(new Ui.Pick(right, y, rightW, "Song speed", () -> String.format(Locale.ROOT, "%.2fx", rate), d -> rate = Math.max(.5, Math.min(2, Math.round((rate + d * .05) * 20) / 20.0))).tip("Slow it down to practice, or speed it up.")); y += h + 2;
            addRenderableWidget(new InstrumentPicker(right, y, rightW, () -> Config.now.instrument, i -> { Config.now.instrument = i; Config.save(); }));
        }
        int by = height - 28, bw = (rightW - 4) / 2;
        if (forGroup) {
            addRenderableWidget(new Ui.Flat(right, by, bw, 20, "Use this song", this::use).accent(Highway.PINK).on(true));
            addRenderableWidget(new Ui.Flat(right + bw + 4, by, bw, 20, "Back", this::onClose));
        } else {
            addRenderableWidget(new Ui.Flat(right, by - 24, rightW, 22, "Play", this::play).accent(Highway.PINK).on(true));
            boolean ok = Session.canTalk();
            int w = (rightW - 12) / 4;
            addRenderableWidget(new Ui.Flat(right, by, w, 18, "Battle", () -> group("battle")).accent(Highway.RED).enabled(ok).tip(ok ? "Up to 4 against 4. Nobody around? The Rhythm Bot plays the other side." : "This server doesn't have the mod, so you can only play alone."));
            addRenderableWidget(new Ui.Flat(right + w + 4, by, w, 18, "Band", () -> group("team")).accent(Highway.LIME).enabled(ok).tip(ok ? "Up to 8 players, each with their own part and instrument." : "This server doesn't have the mod, so you can only play alone."));
            addRenderableWidget(new Ui.Flat(right + (w + 4) * 2, by, w, 18, "Join", () -> minecraft.setScreen(new GroupsScreen(this))).enabled(ok).tip("See who is playing on this server"));
            addRenderableWidget(new Ui.Flat(right + (w + 4) * 3, by, w, 18, "Settings", () -> minecraft.setScreen(new SettingsScreen(this))));
        }
    }

    /** A guitar part suits a guitar, as long as you didn't pick something yourself for it. */
    private void suit() { Part p = part(); if (p != null && dev.rhythmmod.RhythmMod.INSTRUMENTS.containsKey(p.instrument)) Config.now.instrument = p.instrument; }

    private void play() { Library.Entry e = entry(); Part p = part(); if (e != null && p != null) Session.playSolo(e, diff(), p.id, Config.now.instrument, rate, false, stage); }
    private Msg about(Msg m) { Library.Entry e = entry(); return m.with("hash", e.song().id).with("song", Library.about(e.song())).with("diff", diff()); }
    private void group(String mode) {
        if (entry() == null) return;
        Session.lobby = null;
        Msg m = about(Msg.of("create")).with("mode", mode);
        CompoundTag me = new CompoundTag();
        me.putString("instrument", Config.now.instrument);
        me.putString("part", part().id);
        m.with("me", me);
        if (stage != null) m.tag().putLong("stage", stage.asLong());
        Session.send(m);
    }
    private void use() { if (entry() != null) Session.send(about(Msg.of("set"))); minecraft.setScreen(new LobbyScreen()); }
    @Override public void onClose() { minecraft.setScreen(forGroup && Session.lobby != null ? new LobbyScreen() : null); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onFilesDrop(List<Path> files) { Library.add(files); }

    @Override public void tick() {
        if (!had.equals(Library.newest)) { chosen = had = Library.newest; }
        if (seen == Library.version) return;
        seen = Library.version;
        String q = search.toLowerCase(Locale.ROOT).trim();
        List<Library.Entry> l = new ArrayList<>();
        for (Library.Entry e : Library.all()) if (q.isEmpty() || (e.song().title + " " + e.song().artist + " " + e.song().source).toLowerCase(Locale.ROOT).contains(q)) l.add(e);
        l.sort(java.util.Comparator.comparing((Library.Entry e) -> e.folder() == null).thenComparing(e -> e.song().title.toLowerCase(Locale.ROOT)));
        list = l;
        scroll = Math.max(0, Math.min(scroll, list.size() * ROW - (bottom - top)));
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        Ui.panel(g, left, top, listW, bottom - top);
        g.enableScissor(left + 1, top + 1, left + listW - 1, bottom - 1);
        Library.Entry now = entry();
        for (int i = 0; i < list.size(); i++) {
            int y = top + 1 + i * ROW - scroll;
            if (y < top - ROW || y > bottom) continue;
            Library.Entry e = list.get(i);
            boolean on = e == now, hot = mx > left && mx < left + listW && my >= y && my < y + ROW && my > top && my < bottom;
            if (on) g.fill(left + 1, y, left + 4, y + ROW, 0xFF000000 | Highway.PINK);
            if (on || hot) g.fill(left + (on ? 4 : 1), y, left + listW - 1, y + ROW, on ? 0xFF3A2A55 : 0xFF292443);
            String len = String.format("%d:%02d", (int) (e.song().length / 60000), (int) (e.song().length / 1000) % 60);
            g.drawString(font, len, left + listW - 6 - font.width(len), y + 4, Ui.SOFT, false);
            g.drawString(font, Ui.fit(e.song().title, listW - 50), left + 9, y + 4, Ui.TEXT, false);
            g.drawString(font, Ui.fit((e.song().artist.isBlank() ? "" : e.song().artist + " - ") + e.song().source, listW - 20), left + 9, y + 14, 0xFF7F79A3, false);
        }
        if (list.isEmpty()) g.drawCenteredString(font, Library.busy > 0 ? "Loading..." : search.isBlank() ? "No songs yet" : "Nothing like that", left + listW / 2, top + 20, Ui.SOFT);
        g.disableScissor();
        int all = list.size() * ROW, see = bottom - top - 2;
        if (all > see) { int h = Math.max(12, see * see / all), y = top + 1 + (see - h) * scroll / Math.max(1, all - see); g.fill(left + listW - 3, y, left + listW - 1, y + h, 0xFF6A629B); }

        if (now != null) {
            g.pose().pushPose();
            g.pose().translate(right, top, 0);
            g.pose().scale(1.5f, 1.5f, 1);
            g.drawString(font, Ui.fit(now.song().title, (int) (rightW / 1.5)), 0, 0, Ui.TEXT, true);
            g.pose().popPose();
            g.drawString(font, Ui.fit(now.song().artist.isBlank() ? now.song().source : now.song().artist, rightW), right, top + 17, Ui.SOFT, false);
            g.drawString(font, Math.round(now.song().bpmAt(0)) + " BPM   " + (now.song().charts.isEmpty() ? "" : now.song().charts.size() + (now.song().charts.size() == 1 ? " difficulty" : " difficulties")), right, top + 30, 0xFF7F79A3, false);
        }
        // what importing is up to
        List<String> news = new ArrayList<>(Library.NEWS);
        if (!news.isEmpty() || Library.busy > 0) {
            String s = Library.busy > 0 ? (news.isEmpty() ? "Working..." : news.get(news.size() - 1)) + "  " + ".".repeat((int) (System.currentTimeMillis() / 300 % 4)) : news.get(news.size() - 1);
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(s), rightW);
            int n = Math.min(3, lines.size()), y = height - (forGroup ? 34 : 58) - n * 10;
            for (int i = 0; i < n; i++) g.drawString(font, lines.get(i), right, y + i * 10, 0xFF000000 | Highway.LIME, false);
        }
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx < right && my > top) { scroll = (int) Math.max(0, Math.min(Math.max(0, list.size() * ROW - (bottom - top) + 2), scroll - dy * ROW * 2)); return true; }
        return super.mouseScrolled(mx, my, dx, dy);
    }
    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (mx > left && mx < left + listW && my > top && my < bottom) {
            int i = (int) (my - top - 1 + scroll) / ROW;
            if (i < 0 || i >= list.size()) return false;
            Library.Entry e = list.get(i);
            if (button == 1 && e.folder() != null) { // right click twice: gone
                if (e.song().id.equals(chosen) && System.currentTimeMillis() < sure) { Library.remove(e); Library.NEWS.add("Removed " + e.song().title); }
                else { sure = System.currentTimeMillis() + 3000; Library.NEWS.add("Right click again to remove " + e.song().title); }
            }
            if (!e.song().id.equals(chosen)) { chosen = e.song().id; part = ""; if (!forGroup) suit(); }
            return true;
        }
        return false;
    }
}
