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
public class SongScreen extends Screen implements Pad.Spots {
    private static final int ROW = 24;
    private static String chosen = "", part = "", search = "";
    private static double rate = 1;
    private static int scroll;

    private final BlockPos stage;
    /** picking a song for the group instead of playing */
    private final boolean forGroup;
    private EditBox box;
    /** a song, or the heading of a pack when song is null */
    private record Row(String pack, Library.Entry song, int size) {}
    private static final java.util.Set<String> OPEN = new java.util.HashSet<>();
    private List<Row> list = List.of();
    private int seen = -1, left, top, bottom, listW, right, rightW;
    private String had = Library.newest;
    private long sure;
    private String doomed = "";

    public SongScreen(BlockPos stage, boolean forGroup) { super(Component.literal("Freeplay")); this.stage = stage; this.forGroup = forGroup; Library.check(); }

    private Library.Entry entry() { Library.Entry e = Library.get(chosen); if (e != null) return e; for (Row w : list) if (w.song != null) return w.song; return null; }
    private List<String> diffs() { Library.Entry e = entry(); return e == null ? List.of() : List.copyOf(e.song().charts.keySet()); }
    /** levels from A Dance of Fire and Ice start with the version they really are */
    private static String level = "original";
    private boolean level() { Library.Entry e = entry(); return e != null && e.song().scene; }
    private String diff() { List<String> d = diffs(); if (level() && d.contains(level)) return level; if (level() && d.contains(EditorScreen.TRACK)) return EditorScreen.TRACK; return d.isEmpty() ? "" : d.contains(Config.now.diff) ? Config.now.diff : d.get(Math.min(1, d.size() - 1)); }
    private Chart chart() { Library.Entry e = entry(); return e == null ? null : e.song().charts.get(diff()); }
    private Part part() { Chart c = chart(); return c == null ? null : c.parts.getOrDefault(part, c.parts.values().iterator().next()); }

    @Override protected void init() {
        left = 8; top = 32; bottom = height - 10;
        listW = Math.max(150, (int) (width * .46));
        right = left + listW + 10;
        rightW = width - right - 8;
        box = addRenderableWidget(new EditBox(font, left, 10, listW - 136, 16, Component.literal("Search")));
        box.setHint(Component.literal("Search songs"));
        box.setValue(search);
        box.setResponder(s -> { search = s; scroll = 0; seen = -1; });
        addRenderableWidget(new Ui.Flat(left + listW - 132, 10, 66, 16, "Find songs", () -> minecraft.setScreen(new BrowseScreen(this))).accent(Highway.PINK).tip("Search eleven song sites and get songs without leaving the game"));
        addRenderableWidget(new Ui.Flat(left + listW - 62, 10, 62, 16, "Import...", () -> Util.getPlatform().openFile(Library.inbox().toFile())).accent(Highway.LIME)
            .tip("Opens the import folder. Put songs in it and come back, or just drop files onto this window. Zips, 7z and rar work, whole FNF week mods too. It knows over 60 kinds of files, and makes a chart for any plain audio file."));
        int y = top + 46, h = 18;
        addRenderableWidget(new Ui.Pick(right, y, rightW, "Difficulty", this::diff, d -> { List<String> l = diffs(); if (!l.isEmpty() && level()) level = l.get(Ui.wrap(l.indexOf(diff()) + d, l.size())); else if (!l.isEmpty()) { Config.now.diff = l.get(Ui.wrap(l.indexOf(diff()) + d, l.size())); Config.save(); } })); y += h;
        if (!forGroup) {
            addRenderableWidget(new Ui.Pick(right, y, rightW, "Play as", () -> { Part p = part(); return p == null ? "-" : p.name + " (" + p.notes.size() + ")"; }, d -> { Chart c = chart(); if (c != null) { List<String> l = List.copyOf(c.parts.keySet()); part = l.get(Ui.wrap(l.indexOf(part().id) + d, l.size())); suit(); } })
                .tip("Whose notes you play. The number is how many there are.")); y += h;
            addRenderableWidget(new Ui.Pick(right, y, rightW, "Song speed", () -> String.format(Locale.ROOT, "%.2fx", rate), d -> rate = Math.max(.5, Math.min(2, Math.round((rate + d * .05) * 20) / 20.0))).tip("Slow it down to practice, or speed it up.")); y += h + 2;
            int q = (rightW - 12) / 4, tw = Config.now.twists.size();
            addRenderableWidget(new Ui.Flat(right, y, q, 16, level() && Config.now.scene > 0 ? "Original" : Styles.now().name, () -> minecraft.setScreen(new StyleScreen(this))).accent(Highway.PINK).tip(level() && Config.now.scene > 0 ? "This one looks the way it does in A Dance of Fire and Ice. Settings > ADOFAI levels changes that." : "Game style: play it like a different rhythm game. There are " + Styles.Style.values().length + "."));
            addRenderableWidget(new Ui.Flat(right + q + 4, y, q, 16, "Twists" + (tw > 0 ? " " + tw : ""), () -> minecraft.setScreen(new TwistScreen(this))).accent(Highway.GOLD).on(tw > 0).tip("Mirror, mines, backwards, hidden and more: changes for songs you know too well"));
            addRenderableWidget(new Ui.Flat(right + (q + 4) * 2, y, q, 16, "Preview", () -> { Library.Entry e = entry(); if (e != null) minecraft.setScreen(new PreviewScreen(this, e, diff(), part().id, rate)); }).accent(Highway.CYAN).tip("Watch it play itself first"));
            addRenderableWidget(new Ui.Flat(right + (q + 4) * 3, y, rightW - (q + 4) * 3, 16, "Edit", () -> { Library.Entry e = entry(); if (e != null) minecraft.setScreen(new EditorScreen(this, e, diff(), part().id)); }).accent(Highway.LIME).tip("The charter: change this song's notes, make a new level for it, or lay a track like the ones of A Dance of Fire and Ice. To chart a song of your own, drop its music onto this menu first.")); y += 19;
            addRenderableWidget(new InstrumentPicker(right, y, rightW, height - 90 - y, () -> Config.now.instrument, i -> { Config.now.instrument = i; Config.save(); }));
        }
        int by = height - 28, bw = (rightW - 4) / 2;
        if (forGroup) {
            addRenderableWidget(new Ui.Flat(right, by, bw, 20, "Use this song", this::use).accent(Highway.PINK).on(true));
            addRenderableWidget(new Ui.Flat(right + bw + 4, by, bw, 20, "Back", this::onClose));
        } else {
            Library.Entry e = entry();
            boolean week = e != null && !e.song().pack.isBlank() && Week.of(e.song().pack).size() > 1;
            addRenderableWidget(new Ui.Flat(right, by - 24, week ? bw : rightW, 22, "Play", this::play).accent(Highway.PINK).on(true));
            if (week) addRenderableWidget(new Ui.Flat(right + bw + 4, by - 24, bw, 22, "Play from here on", () -> { Part p = part(); if (entry() != null && p != null) Week.start(entry(), diff(), p.id, rate); }).accent(Highway.CYAN).tip("This song and the rest of " + e.song().pack + ", one after the other, with one score"));
            boolean ok = Session.canTalk();
            int w = (rightW - 20) / 6;
            addRenderableWidget(new Ui.Flat(right, by, w, 18, "Battle", () -> group("battle")).accent(Highway.RED).enabled(ok).tip(ok ? "Up to 4 against 4. Nobody around? The Rhythm Bot plays the other side." : "This server doesn't have the mod, so you can only play alone."));
            addRenderableWidget(new Ui.Flat(right + w + 4, by, w, 18, "Band", () -> group("team")).accent(Highway.LIME).enabled(ok).tip(ok ? "Up to 8 players, each with their own part and instrument." : "This server doesn't have the mod, so you can only play alone."));
            addRenderableWidget(new Ui.Flat(right + (w + 4) * 2, by, w, 18, "Join", () -> minecraft.setScreen(new GroupsScreen(this))).enabled(ok).tip("See who is playing on this server"));
            addRenderableWidget(new Ui.Flat(right + (w + 4) * 3, by, w, 18, "Poses", () -> minecraft.setScreen(new PoseScreen(this))).tip("Pick a style and make your own poses"));
            addRenderableWidget(new Ui.Flat(right + (w + 4) * 5, by, w, 18, "Help", () -> minecraft.setScreen(new GuideScreen(this, 0))).accent(Highway.LIME).tip("The tutorial, and how everything works"));
            addRenderableWidget(new Ui.Flat(right + (w + 4) * 4, by, w, 18, "Settings", () -> minecraft.setScreen(new SettingsScreen(this))));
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
        me.put("poses", PoseSet.of(Config.now.instrument).tag());
        m.with("me", me);
        if (stage != null) m.tag().putLong("stage", stage.asLong());
        Session.send(m);
    }
    private void use() { if (entry() != null) Session.send(about(Msg.of("set"))); minecraft.setScreen(new LobbyScreen()); }
    @Override public void onClose() { if (!forGroup && Stagehand.here && !(Session.lobby != null && !Session.lobby.getString("mode").equals("solo"))) { Preview.stop(); Stagehand.leave(); return; } minecraft.setScreen(forGroup && Session.lobby != null ? new LobbyScreen() : forGroup ? null : new HomeScreen(stage)); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onFilesDrop(List<Path> files) { Library.add(files); }

    void start() { if (forGroup) use(); else play(); }
    @Override public List<int[]> spots() { List<int[]> l = new ArrayList<>(); for (int i = 0; i < list.size(); i++) { int y = top + 1 + i * ROW - scroll; if (y >= top - 2 && y + ROW <= bottom + 2) l.add(new int[]{left + 2, y, listW - 6, ROW}); } return l; }

    @Override public void tick() {
        Preview.want(entry());
        if (!Config.now.met && !forGroup) { Config.now.met = true; Config.save(); minecraft.setScreen(new GuideScreen(this, 0)); return; }
        if (!had.equals(Library.newest)) { chosen = had = Library.newest; Library.Entry e = Library.get(chosen); if (e != null && !e.song().pack.isBlank()) OPEN.add(e.song().pack); rebuildWidgets(); }
        if (seen == Library.version) return;
        seen = Library.version;
        String q = search.toLowerCase(Locale.ROOT).trim();
        List<Row> l = new ArrayList<>(), last = new ArrayList<>();
        java.util.TreeMap<String, List<Library.Entry>> packs = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<Library.Entry> all = new ArrayList<>(Library.all());
        all.sort(java.util.Comparator.comparing(e -> e.song().title.toLowerCase(Locale.ROOT)));
        all.removeIf(e -> Secret.hidden(e.song()));
        for (Library.Entry e : all) {
            if (!q.isEmpty()) { if ((e.song().title + " " + e.song().artist + " " + e.song().source + " " + e.song().pack).toLowerCase(Locale.ROOT).contains(q)) l.add(new Row("", e, 0)); }
            else if (!e.song().pack.isBlank()) packs.computeIfAbsent(e.song().pack, k -> new ArrayList<>()).add(e);
            else (e.folder() == null ? last : l).add(new Row("", e, 0));
        }
        packs.forEach((k, v) -> {
            l.add(new Row(k, null, v.size()));
            v.sort(java.util.Comparator.comparingInt(e -> e.song().order));
            if (OPEN.contains(k)) for (Library.Entry e : v) l.add(new Row(k, e, 0));
        });
        l.addAll(last);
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
            Row w = list.get(i);
            Library.Entry e = w.song;
            boolean on = e != null && e == now, hot = mx > left && mx < left + listW && my >= y && my < y + ROW && my > top && my < bottom;
            if (on) g.fill(left + 1, y, left + 4, y + ROW, 0xFF000000 | Highway.PINK);
            if (on || hot) g.fill(left + (on ? 4 : 1), y, left + listW - 1, y + ROW, on ? 0xFF3A2A55 : 0xFF292443);
            if (e == null) {
                g.fill(left + 1, y + ROW - 1, left + listW - 1, y + ROW, Ui.LINE);
                g.drawString(font, OPEN.contains(w.pack) ? "-" : "+", left + 9, y + 8, 0xFF000000 | Highway.CYAN, false);
                String c = w.size + (w.size == 1 ? " song" : " songs");
                g.drawString(font, c, left + listW - 6 - font.width(c), y + 8, Ui.SOFT, false);
                g.drawString(font, Ui.fit(w.pack, listW - 40 - font.width(c)), left + 20, y + 8, 0xFF000000 | Highway.CYAN, false);
                continue;
            }
            int in = w.pack.isEmpty() ? 0 : 9;
            if (e.song().id.equals(Preview.playing())) for (int b = 0; b < 3; b++) { int k = (int) (3 + 5 * Math.abs(Math.sin(System.nanoTime() / 1.7e8 + b * 1.9))); g.fill(left + listW - 46 + b * 3, y + 12 - k, left + listW - 44 + b * 3, y + 12, 0xFF000000 | Highway.PINK); }
            String len = String.format("%d:%02d", (int) (e.song().length / 60000), (int) (e.song().length / 1000) % 60);
            g.drawString(font, len, left + listW - 6 - font.width(len), y + 4, Ui.SOFT, false);
            g.drawString(font, Ui.fit(e.song().title, listW - 50 - in), left + 9 + in, y + 4, Ui.TEXT, false);
            g.drawString(font, Ui.fit((e.folder() == null || e.song().artist.isBlank() ? "" : e.song().artist + " - ") + e.song().source, listW - 20 - in), left + 9 + in, y + 14, 0xFF7F79A3, false);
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
            g.drawString(font, Ui.fit(now.folder() == null || now.song().artist.isBlank() ? now.song().source : now.song().artist, rightW), right, top + 17, Ui.SOFT, false);
            g.drawString(font, Ui.fit((now.song().pack.isBlank() ? "" : now.song().pack + "   ") + Math.round(now.song().bpmAt(0)) + " BPM   " + (now.song().charts.isEmpty() ? "" : now.song().charts.size() + (now.song().charts.size() == 1 ? " difficulty" : " difficulties")), rightW), right, top + 30, 0xFF7F79A3, false);
        }
        if (Pad.active() && Pad.there()) g.drawString(font, Pad.button(Pad.A) + " choose   " + Pad.button(Pad.B) + " back   " + Pad.button(Pad.Y) + " play" + (Pad.wii ? "" : "   LB/RB scroll"), right, 13, Ui.SOFT, false);
        if (!forGroup) { g.pose().pushPose(); g.pose().translate(width - 8 - font.width("Freeplay") * 1.5, 6, 0); g.pose().scale(1.5f, 1.5f, 1); g.drawString(font, "Freeplay", 0, 0, 0xFF000000 | Highway.CYAN, true); g.pose().popPose(); }
        if (now != null && !forGroup && part() != null) {
            Scores.Best b = Scores.of(Scores.song(now.song().id, diff(), part().id));
            if (b != null) { String q = "Best " + String.format("%,d", b.score) + "  " + String.format(Locale.ROOT, "%.1f%%", b.acc * 100) + (b.missed == 0 ? "  FC" : ""); g.drawString(font, q, width - 8 - font.width(q), top + 17, 0xFF000000 | Highway.GOLD, false); }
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
            Library.Entry e = list.get(i).song;
            if (e == null) {
                String pack = list.get(i).pack;
                if (button == 1) { // right click twice: the whole pack goes
                    if (Week.of(pack).stream().allMatch(x -> x.folder() == null)) return true; // it came with the mod
                    if (("p" + pack).equals(doomed) && System.currentTimeMillis() < sure) { for (Library.Entry x : Week.of(pack)) Library.remove(x); Library.NEWS.add("Removed " + pack); }
                    else { doomed = "p" + pack; sure = System.currentTimeMillis() + 3000; Library.NEWS.add("Right click again to remove all of " + pack); }
                    return true;
                }
                if (!OPEN.remove(pack)) OPEN.add(pack);
                seen = -1;
                return true;
            }
            if (button == 1 && e.folder() != null) { // right click twice: gone
                if (e.song().id.equals(doomed) && System.currentTimeMillis() < sure) { Library.remove(e); Library.NEWS.add("Removed " + e.song().title); }
                else { doomed = e.song().id; sure = System.currentTimeMillis() + 3000; Library.NEWS.add("Right click again to remove " + e.song().title); }
            }
            if (!e.song().id.equals(chosen)) { chosen = e.song().id; part = ""; if (!forGroup) suit(); rebuildWidgets(); }
            return true;
        }
        return false;
    }
}
