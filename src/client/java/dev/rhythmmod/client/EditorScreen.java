package dev.rhythmmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Editing;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Song;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

/** Make your own charts, or change the ones you have. Time runs down the middle: click to put a note, drag to make it long, and press Try it. */
public class EditorScreen extends Screen {
    static final String ID = "rhythmmod-editor";
    /** where to go back to after trying a chart out */
    static Screen back;
    /** the level that goes with a track */
    static final String TRACK = "track";

    private static final int[] SNAPS = {1, 2, 3, 4, 6, 8, 12, 16};
    private static final String[] KINDS = {"Normal", "Mine", "Death", "Must-hit", "Heal", "Gold", "Boomerang", "Ghost", "Lane change", "Other pose", "No pose"};
    /** name, what it's called inside, text it starts with, what the text is ("" = none), first number, its step, its name, second number, its step, its name */
    private static final Object[][] EVENTS = {
        {"Flash", "flash", "FFFFFF", "Colour", .5, .1, "Seconds", 0.0, 0.0, ""}, {"Shake", "shake", "", "", .5, .1, "Seconds", .6, .1, "Strength"},
        {"Zoom punch", "zoom", "", "", .15, .05, "How far", 0.0, 0.0, ""}, {"Zoom to", "zoomto", "", "", 1.2, .1, "Size", 1.0, .25, "Seconds"},
        {"Note speed", "speed", "", "", 1.5, .1, "Times", 1.0, .25, "Seconds"}, {"Spin", "spin", "", "", 1.0, 1.0, "Turns", 1.0, .25, "Seconds"}, {"Tilt", "tilt", "", "", 10.0, 5.0, "Degrees", .5, .25, "Seconds"},
        {"Upside down", "flip", "", "", 1.0, 1.0, "1 on, 0 off", 0.0, 0.0, ""}, {"Swap sides", "swap", "", "", 1.0, 1.0, "1 on, 0 off", 0.0, 0.0, ""}, {"Wobble", "wobble", "", "", 1.0, 1.0, "1 on, 0 off", 0.0, 0.0, ""},
        {"Overlay", "overlay", "rain", "Which", 0.0, 1.0, "Seconds, 0 = stays", .8, .1, "Strength, 0 = off"}, {"Fade", "fade", "000000", "Colour", 1.0, .25, "Seconds", .85, .05, "How dark"},
        {"Text", "text", "Hello!", "Text", 2.0, .5, "Seconds", 0.0, 0.0, ""}, {"Section name", "section", "Chorus", "Text", 0.0, 0.0, "", 0.0, 0.0, ""}, {"New singer", "singer", "Somebody", "Name", 0.0, 0.0, "", 0.0, 0.0, ""},
        {"Hype", "kiai", "", "", 1.0, 1.0, "1 on, 0 off", 0.0, 0.0, ""}, {"Hide notes", "hud", "", "", 0.0, 1.0, "0 hide, 1 show", .5, .25, "Seconds"}};
    private static final String[] OVERLAYS = {"rain", "snow", "stars", "static", "vhs", "glitch", "fire", "hearts", "petals", "glow", "vignette", "blood", "bars", "spotlight", "grey", "sepia"};

    private static int snap = 3, zoom = 64, event;
    private static double pace = 1;
    private static boolean ticks = true, clicks;
    private static Kind kind = Kind.NORMAL;

    private final Screen from;
    private Library.Entry entry;
    private final Editing ed;
    /** the track and its looks, when it has one; changed = it has to be written down */
    private com.google.gson.JsonObject road;
    private boolean laid;
    private String week;
    private List<SongPlayer.Track> tracks;
    private SongPlayer sound;
    private float[] wave = {};
    private double at, last;
    private boolean playing, helping;
    private String said = "Loading the music...";
    private long saidAt = System.currentTimeMillis(), leave;
    private String title, artist, words = "FFFFFF";
    private double a = .5, b;
    private EditBox text;
    private int gx, line, top, bottom, laneW, cueX;
    /** the note being drawn out, and the notes being held down while recording */
    private int dragging = -1;
    private final Note[] held = new Note[9];
    private double selA = Double.NaN, selB;
    private boolean selecting;
    private final List<Long> taps = new ArrayList<>();

    EditorScreen(Screen from, Library.Entry e, String diff, String part) {
        super(Component.literal("Chart editor"));
        this.from = from;
        entry = e;
        ed = new Editing(e.song(), diff, part);
        title = e.song().title; artist = e.song().artist;
        week = e.folder() == null ? "" : e.song().pack;
        if (e.song().scene) road = Scene.source(e);
        pickEvent(event);
        CompletableFuture.supplyAsync(() -> { List<SongPlayer.Track> l = Session.tracks(e, e.song(), false); wave = wave(l, e.song().length); return l; }).whenComplete((l, err) -> Minecraft.getInstance().execute(() -> { tracks = l == null ? List.of() : l; say(err != null ? "The music can't be played" : "Click to put a note. Drag it down to make it long. F1 shows all the keys."); if (minecraft != null && minecraft.screen == this) open(); }));
    }
    /** How loud it is, 250 times a second. */
    private static float[] wave(List<SongPlayer.Track> l, double ms) {
        float[] w = new float[(int) (Math.min(ms, 3.6e6) / 4) + 2];
        for (SongPlayer.Track t : l) { short[] d = t.pcm().data(); int c = t.pcm().channels(); double k = 250.0 / t.pcm().rate() / c; for (int i = 0; i < d.length; i += c) { int q = (int) (i * k); if (q >= w.length) break; w[q] = Math.max(w[q], Math.abs(d[i]) / 32768f); } }
        return w;
    }
    private void open() { if (sound != null) sound.close(); sound = new SongPlayer(tracks, at, pace); }
    private void say(String s) { said = s; saidAt = System.currentTimeMillis(); }
    private Song song() { return ed.song; }
    private int snaps() { return SNAPS[snap]; }
    private double y(double ms) { return line + (song().beatAt(ms) - song().beatAt(at)) * zoom; }
    private double ms(double y) { return ed.beat(song().beatAt(at) + (y - line) / zoom); }
    private void go(double t) { at = Math.max(-1500, Math.min(song().length + 1000, t)); last = at; if (sound != null) { sound.seek(at); if (playing) sound.play(); } }
    private void play() { if (sound == null) return; playing = !playing; if (playing) { sound.seek(at); sound.play(); last = at; } else { sound.pause(); at = ed.snap(at, snaps()); } rebuildWidgets(); }
    private boolean typing() { return getFocused() instanceof EditBox b && b.isFocused(); }

    @Override protected void init() {
        if (tracks != null && sound == null) open();
        top = 24; bottom = height - 40; line = top + (bottom - top) / 4;
        int w = Math.max(118, Math.min(150, width / 4)), x = 6, h = Math.max(13, Math.min(18, (bottom - 26) / 14)), y = 26, n = ed.part().lanes;
        int rw = Math.max(110, Math.min(150, width / 4)), rx = width - rw - 6;
        laneW = Math.max(14, Math.min(28, (rx - x - w - 100) / n));
        gx = x + w + 34; cueX = gx + n * laneW + 6;
        EditBox t = addRenderableWidget(new EditBox(font, x + 1, y, w - 2, h - 3, Component.literal("Title"))); t.setMaxLength(120); t.setValue(title); t.setResponder(s -> { title = s; ed.dirty = true; }); y += h;
        EditBox q = addRenderableWidget(new EditBox(font, x + 1, y, w - 2, h - 3, Component.literal("Artist"))); q.setMaxLength(120); q.setHint(Component.literal("Artist")); q.setValue(artist); q.setResponder(s -> { artist = s; ed.dirty = true; }); y += h;
        List<String> ds = List.copyOf(song().charts.keySet()), ps = List.copyOf(ed.chart().parts.keySet());
        addRenderableWidget(new Ui.Pick(x, y, w, "Level", () -> ed.diff, d -> { ed.diff = ds.get(Ui.wrap(ds.indexOf(ed.diff) + d, ds.size())); ed.part(); rebuildWidgets(); })); y += h;
        int third = (w - 6) / 3;
        addRenderableWidget(new Ui.Flat(x, y, third, h - 2, "New", () -> { ed.add("my level", false); say("An empty level. Copy keeps the notes instead."); rebuildWidgets(); }).accent(Highway.LIME).tip("A new, empty level for this part"));
        addRenderableWidget(new Ui.Flat(x + third + 3, y, third, h - 2, "Copy", () -> { ed.add(ed.diff + " 2", true); rebuildWidgets(); }).tip("A new level that starts like this one"));
        addRenderableWidget(new Ui.Flat(x + (third + 3) * 2, y, third, h - 2, "Delete", () -> { if (!ed.remove()) say("It's the only level"); rebuildWidgets(); }).accent(Highway.RED).tip("Take this level out of the song")); y += h;
        addRenderableWidget(new Ui.Pick(x, y, w, "Part", () -> ed.part().name, d -> { ed.part = ps.get(Ui.wrap(ps.indexOf(ed.part().id) + d, ps.size())); rebuildWidgets(); })); y += h;
        addRenderableWidget(new Ui.Pick(x, y, w, "Lanes", () -> String.valueOf(ed.part().lanes), d -> { int to = Ui.wrap(Math.max(0, ed.part().lanes - 3) + d, 7); ed.lanes(to == 0 ? 2 : to + 3); rebuildWidgets(); }).tip("Fewer lanes takes away the notes that don't fit")); y += h;
        addRenderableWidget(new Ui.Pick(x, y, w, "Grid", () -> "1/" + snaps() + " beat", d -> snap = Ui.wrap(snap + d, SNAPS.length)).tip("Where notes can go")); y += h;
        addRenderableWidget(new Ui.Pick(x, y, w, "Pace", () -> Math.round(pace * 100) + "%", d -> { pace = Math.max(.25, Math.min(1.5, Math.round((pace + d * .25) * 4) / 4.0)); if (sound != null) { boolean p = playing; sound.pause(); open(); if (p) sound.play(); } }).tip("How fast the music plays while you work")); y += h;
        addRenderableWidget(new Ui.Pick(x, y, w, "BPM", () -> String.format(Locale.ROOT, "%.2f", song().timing.get(0)[1]).replaceAll("\\.?0+$", ""), d -> ed.tempo(song().timing.get(0)[1] + d * (hasShiftDown() ? .05 : 1), song().timing.get(0)[0])).tip("Hold Shift for small steps, or tap T along with the music")); y += h;
        addRenderableWidget(new Ui.Pick(x, y, w, "First beat", () -> Math.round(song().timing.get(0)[0]) + " ms", d -> ed.tempo(song().timing.get(0)[1], song().timing.get(0)[0] + d * (hasShiftDown() ? 1 : 10))).tip("Move it until the lines sit on the loud spots of the wave")); y += h;
        addRenderableWidget(new Ui.Pick(x, y, w, "Hit sounds", () -> ticks ? "On" : "Off", d -> ticks = !ticks)); y += h;
        addRenderableWidget(new Ui.Pick(x, y, w, "Metronome", () -> clicks ? "On" : "Off", d -> clicks = !clicks)); y += h;
        addRenderableWidget(new Ui.Pick(x, y, w, "Note speed", () -> String.format(Locale.ROOT, "%.1fx", ed.chart().speed), d -> { ed.chart().speed = Math.max(.3, Math.min(6, Math.round((ed.chart().speed + d * .1) * 10) / 10.0)); ed.dirty = true; }).tip("How fast this level's notes come when it's played"));

        y = 26;
        int half = (rw - 4) / 2;
        Object[][] bs = {{"Undo", (Runnable) () -> say(ed.undo() ? "Undone" : "Nothing to undo"), "Ctrl+Z"}, {"Redo", (Runnable) () -> say(ed.redo() ? "Done again" : "Nothing to redo"), "Ctrl+Y"}, {"Mirror", (Runnable) this::mirror, "Left and right change places, in the selection or everywhere"}, {"Tidy up", (Runnable) () -> say(ed.align(snaps()) + " notes moved onto the grid"), "Puts every note on the nearest grid line"}};
        for (int i = 0; i < 4; i++) { Runnable r = (Runnable) bs[i][1]; addRenderableWidget(new Ui.Flat(rx + i % 2 * (half + 4), y + i / 2 * h, half, h - 2, (String) bs[i][0], r).tip((String) bs[i][2])); }
        y += h * 2 + 4;
        addRenderableWidget(new Ui.Pick(rx, y, rw, "Note", () -> KINDS[kind.ordinal()], d -> kind = Kind.values()[Ui.wrap(kind.ordinal() + d, Kind.values().length)]).tip("What kind of note you put down. Right-click a note to turn it into this kind.")); y += h + 14;
        addRenderableWidget(new Ui.Pick(rx, y, rw, "Event", () -> (String) EVENTS[event][0], d -> { pickEvent(Ui.wrap(event + d, EVENTS.length)); rebuildWidgets(); }).tip("Then click in the Events column to put it there. Click one to take it away.")); y += h;
        Object[] e = EVENTS[event];
        text = null;
        if (e[1].equals("overlay")) { addRenderableWidget(new Ui.Pick(rx, y, rw, "Which", () -> words, d -> words = OVERLAYS[Ui.wrap(List.of(OVERLAYS).indexOf(words) + d, OVERLAYS.length)])); y += h; }
        else if (!((String) e[3]).isEmpty()) { text = addRenderableWidget(new EditBox(font, rx + 1, y, rw - 2, h - 3, Component.literal((String) e[3]))); text.setMaxLength(100); text.setValue(words); text.setResponder(s -> words = s); y += h; }
        if ((double) e[5] > 0) { addRenderableWidget(new Ui.Pick(rx, y, rw, (String) e[6], () -> number(a), d -> a = step(a, d * (double) e[5], e[1].equals("spin") || e[1].equals("tilt") ? -90 : 0, 90))); y += h; }
        if ((double) e[8] > 0) { addRenderableWidget(new Ui.Pick(rx, y, rw, (String) e[9], () -> number(b), d -> b = step(b, d * (double) e[8], 0, 60))); y += h; }

        EditBox k = addRenderableWidget(new EditBox(font, rx + 1, y + 2, rw - 46, h - 3, Component.literal("Week"))); k.setMaxLength(60); k.setHint(Component.literal("Week (optional)")); k.setValue(week); k.setResponder(v -> { week = v; ed.dirty = true; });
        k.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Songs with the same week name end up together in the Weeks menu")));
        addRenderableWidget(new Ui.Flat(rx + rw - 40, y + 1, 40, h - 2, "No. " + Math.max(1, song().order), () -> { song().order = Math.max(1, song().order) % 12 + 1; ed.dirty = true; rebuildWidgets(); }).tip("Which song of the week it is")); y += h + 4;
        addRenderableWidget(new Ui.Flat(rx, y, rw, h, road == null ? "Make a track..." : "Track...", () -> minecraft.setScreen(new TrackScreen(this, tracks))).accent(0xFF8A4A).enabled(tracks != null).tip("A road like in A Dance of Fire and Ice, made from these notes. Then change it tile by tile, and add cameras, filters and pictures.")); y += h;

        int by = height - 22;
        addRenderableWidget(new Ui.Flat(6, by, 62, 18, playing ? "Pause" : "Listen", this::play).accent(Highway.LIME).on(playing).tip("Space"));
        addRenderableWidget(new Ui.Flat(72, by, 62, 18, "Try it", this::test).accent(Highway.PINK).on(true).tip("Play your chart from here. Enter does the same."));
        addRenderableWidget(new Ui.Flat(138, by, 44, 18, "Keys", () -> { helping = !helping; }).tip("F1"));
        addRenderableWidget(new Ui.Flat(width - 200, by, 62, 18, "Share", this::share).tip("Saves it, and makes one file you can give to a friend. They drop it onto their song menu."));
        addRenderableWidget(new Ui.Flat(width - 134, by, 62, 18, "Save", () -> save(null)).accent(Highway.LIME).on(ed.dirty).tip("Ctrl+S"));
        addRenderableWidget(new Ui.Flat(width - 68, by, 62, 18, "Done", this::onClose));
    }
    private static String number(double v) { return String.format(Locale.ROOT, "%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", ""); }
    private static double step(double v, double d, double lo, double hi) { return Math.max(lo, Math.min(hi, Math.round((v + d) * 100) / 100.0)); }
    private void pickEvent(int i) { event = i; words = (String) EVENTS[i][2]; a = (double) EVENTS[i][4]; b = (double) EVENTS[i][7]; }
    private void mirror() { if (Double.isNaN(selA)) ed.mirror(-1e9, 1e9); else ed.mirror(Math.min(selA, selB), Math.max(selA, selB)); say("Mirrored"); }

    // ---------------------------------------------------------------- trying, saving, sharing

    private Song done() { song().title = title.isBlank() ? "Untitled" : title.trim(); song().artist = artist.trim(); Song s = ed.done(); if (s == null) say("It needs at least one note first"); else if (!s.charts.containsKey(ed.diff)) { say("This level needs at least one note first"); return null; } return s; }
    private void test() {
        Song s = done();
        if (s == null) return;
        if (playing) play();
        s.id = ID;
        Library.testing = new Library.Entry(s, entry.folder(), false);
        Scene.trying = road;
        back = this;
        Session.start = Math.max(0, at);
        Session.playSolo(Library.testing, ed.diff, s.charts.get(ed.diff).parts.containsKey(ed.part) ? ed.part : s.charts.get(ed.diff).parts.keySet().iterator().next(), Config.now.instrument, 1, false, null);
    }
    /** What the track editor made: its tiles are the notes of a level of their own. */
    void take(com.google.gson.JsonObject level, com.google.gson.JsonObject files) {
        dev.rhythmmod.song.Level l = new dev.rhythmmod.song.Level(level);
        road = new com.google.gson.JsonObject();
        road.add("files", files); road.add("level", level);
        String to = song().charts.containsKey("original") ? "original" : TRACK, part = ed.part;
        if (!ed.diff.equals(to)) if (song().charts.containsKey(to)) ed.diff = to; else { ed.add(to, false); ed.diff = to; }
        ed.part = part;
        ed.part();
        ed.mark();
        List<Note> n = dev.rhythmmod.song.Track.notes(l, ed.part().id, "", "").notes;
        ed.notes().clear();
        ed.notes().addAll(n);
        song().scene = true;
        ed.dirty = laid = true;
        say("The track is the level \"" + to + "\" now");
    }
    void test(double from) { double was = at; at = from; test(); at = was; }
    com.google.gson.JsonObject road() { return road; }
    Library.Entry entry() { return entry; }
    private void save(Runnable then) {
        Song s = done();
        if (s == null) return;
        boolean mine = entry.folder() != null && song().source.equals(Library.MINE);
        s.source = Library.MINE;
        s.pack = week.trim();
        s.order = Math.max(1, s.order);
        // what came with the mod or from somebody else stays the way it is: this becomes a song of its own
        if (!mine && s.title.equals(entry.song().title)) s.title += " (my chart)";
        say("Saving...");
        Library.keep(s, entry.folder(), mine, laid || entry.folder() == null ? road : null, (e, err) -> {
            if (e == null) { say("It couldn't be saved: " + err); return; }
            entry = e;
            song().source = Library.MINE;
            title = e.song().title;
            ed.dirty = laid = false;
            say("Saved as " + title);
            if (minecraft != null && minecraft.screen == this) rebuildWidgets();
            if (then != null) then.run();
        });
    }
    private void share() { save(() -> Library.share(entry, (p, err) -> { if (p == null) say("That didn't work: " + err); else { say("Made " + p.getFileName()); net.minecraft.Util.getPlatform().openFile(p.getParent().toFile()); } })); }
    @Override public void onClose() {
        if (ed.dirty && System.currentTimeMillis() > leave) { leave = System.currentTimeMillis() + 4000; say("Not saved yet! Press Save, or Done again to throw your changes away."); return; }
        minecraft.setScreen(from);
    }
    @Override public void removed() { playing = false; if (sound != null) sound.close(); sound = null; Pad.catcher = null; }
    @Override public boolean isPauseScreen() { return false; }

    // ---------------------------------------------------------------- mouse and keys

    private int lane(double mx) { int l = (int) Math.floor((mx - gx) / laneW); return l < 0 || l >= ed.part().lanes ? -1 : l; }
    private double near() { return Math.max(18, 30000 / song().bpmAt(at) / snaps() * .95); }
    private boolean bar(double my) { return my > bottom + 2 && my < bottom + 16; }
    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (helping) { helping = false; return true; }
        if (super.mouseClicked(mx, my, button)) return true;
        setFocused(null);
        if (bar(my)) { go((mx - 6) / (width - 12) * song().length); return true; }
        if (my < top || my > bottom) return false;
        double t = ed.snap(ms(my), snaps());
        if (hasShiftDown() && mx > gx - 34 && mx < cueX + 60) { selecting = true; selA = selB = t; return true; }
        int l = lane(mx);
        if (l >= 0) {
            int i = ed.at(ms(my), l, Math.max(near(), 6.0 / zoom * 60000 / song().bpmAt(at)));
            if (button == 1) { if (i >= 0) ed.kind(i, ed.notes().get(i).kind() == kind ? Kind.NORMAL : kind); return true; }
            if (i >= 0) { ed.mark(); ed.notes().remove(i); tick(.8f); return true; }
            ed.mark();
            ed.put(new Note(Math.max(0, t), l, 0, -1, kind));
            dragging = ed.at(Math.max(0, t), l, 2);
            tick(1.2f);
            return true;
        }
        if (mx >= cueX && mx < cueX + 64) {
            if (ed.uncue(ms(my), 7.0 / zoom * 60000 / song().bpmAt(at))) { say("Event taken away"); return true; }
            Object[] e = EVENTS[event];
            ed.cue(new Cue(Math.max(0, t), (String) e[1], e[1].equals("singer") ? ed.part().id : "", words.replace("#", ""), a, b));
            say(e[0] + " added");
            return true;
        }
        selA = Double.NaN;
        return true;
    }
    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (selecting) { selB = ed.snap(ms(my), snaps()); return true; }
        if (dragging >= 0 && dragging < ed.notes().size()) { ed.stretch(dragging, ed.snap(ms(my), snaps())); return true; }
        if (bar(my) && !(getFocused() instanceof EditBox)) { go((mx - 6) / (width - 12) * song().length); return true; }
        return super.mouseDragged(mx, my, button, dx, dy);
    }
    @Override public boolean mouseReleased(double mx, double my, int button) { dragging = -1; if (selecting) { selecting = false; if (selA == selB) selA = Double.NaN; else say(ed.between(Math.min(selA, selB), Math.max(selA, selB)).size() + " notes selected. Ctrl+C copies, Ctrl+X cuts, Delete removes."); } return super.mouseReleased(mx, my, button); }
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (super.mouseScrolled(mx, my, dx, dy)) return true;
        if (hasControlDown()) { zoom = (int) Math.max(16, Math.min(320, zoom * (dy > 0 ? 1.25 : .8))); return true; }
        move(-Math.signum(dy) / (hasShiftDown() ? snaps() : Math.min(snaps(), 2)));
        return true;
    }
    private void move(double beats) { double b = Math.round((song().beatAt(at) + beats) * snaps()) / (double) snaps(); go(ed.beat(b)); }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_F1) { helping = !helping; return true; }
        if (key == GLFW.GLFW_KEY_ESCAPE) { if (helping) { helping = false; return true; } if (typing()) { setFocused(null); return true; } onClose(); return true; }
        if (typing()) { if (key == GLFW.GLFW_KEY_ENTER) { setFocused(null); return true; } return super.keyPressed(key, scan, mods); }
        if (hasControlDown()) {
            double lo = Math.min(selA, selB), hi = Math.max(selA, selB);
            switch (key) {
                case GLFW.GLFW_KEY_Z -> say(ed.undo() ? "Undone" : "Nothing to undo");
                case GLFW.GLFW_KEY_Y -> say(ed.redo() ? "Done again" : "Nothing to redo");
                case GLFW.GLFW_KEY_S -> save(null);
                case GLFW.GLFW_KEY_A -> { selA = 0; selB = song().length; say("Everything selected"); }
                case GLFW.GLFW_KEY_C -> say(Double.isNaN(selA) ? "Hold Shift and drag to select first" : ed.copy(lo, hi) + " notes copied. Ctrl+V puts them at the pink line.");
                case GLFW.GLFW_KEY_X -> say(Double.isNaN(selA) ? "Hold Shift and drag to select first" : ed.cut(lo, hi) + " notes cut");
                case GLFW.GLFW_KEY_V -> { int k = ed.paste(ed.snap(at, snaps())); say(k == 0 ? "Nothing copied yet" : k + " notes pasted"); }
                default -> { }
            }
            rebuildWidgets();
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_SPACE -> { if (ed.part().lanes == 4 || !playing) { play(); return true; } }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> { test(); return true; }
            case GLFW.GLFW_KEY_UP -> { move(-1.0 / snaps()); return true; }
            case GLFW.GLFW_KEY_DOWN -> { move(1.0 / snaps()); return true; }
            case GLFW.GLFW_KEY_PAGE_UP -> { move(-4); return true; }
            case GLFW.GLFW_KEY_PAGE_DOWN -> { move(4); return true; }
            case GLFW.GLFW_KEY_HOME -> { go(0); return true; }
            case GLFW.GLFW_KEY_END -> { go(song().length); return true; }
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> { snap = Math.max(0, Math.min(SNAPS.length - 1, snap + (key == GLFW.GLFW_KEY_LEFT ? -1 : 1))); return true; }
            case GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_BACKSPACE -> { if (!Double.isNaN(selA)) { ed.mark(); List<Note> l = ed.between(Math.min(selA, selB), Math.max(selA, selB)); ed.notes().removeAll(l); say(l.size() + " notes removed"); } return true; }
            default -> { }
        }
        int[] ks = Config.now.keysFor(ed.part().lanes);
        for (int i = 0; i < ks.length && i < ed.part().lanes; i++) if (key == ks[i] || key == GLFW.GLFW_KEY_1 + i) {
            if (held[i] != null) return true;
            double t = Math.max(0, ed.snap(playing ? at : at, snaps()));
            if (!playing) { ed.toggle(t, i, kind, near()); tick(1.2f); return true; }
            ed.mark(); // playing: write down what's tapped
            held[i] = new Note(t, i, 0, -1, kind);
            ed.put(held[i]);
            return true;
        }
        if (key == GLFW.GLFW_KEY_T) { tap(); return true; }
        if (key == GLFW.GLFW_KEY_M) { mirror(); return true; }
        return super.keyPressed(key, scan, mods);
    }
    @Override public boolean keyReleased(int key, int scan, int mods) {
        int[] ks = Config.now.keysFor(ed.part().lanes);
        for (int i = 0; i < ks.length && i < held.length; i++) if ((key == ks[i] || key == GLFW.GLFW_KEY_1 + i) && held[i] != null) {
            double end = ed.snap(at, snaps());
            int k = ed.at(held[i].time(), i, 2);
            if (k >= 0 && at - held[i].time() > 220) ed.stretch(k, end);
            held[i] = null;
        }
        return super.keyReleased(key, scan, mods);
    }
    /** Tapping along finds the tempo. */
    private void tap() {
        long now = System.nanoTime();
        if (!taps.isEmpty() && now - taps.get(taps.size() - 1) > 2_000_000_000L) taps.clear();
        taps.add(now);
        if (taps.size() < 5) { say("Keep tapping T on the beat..."); return; }
        double bpm = 60e9 * (taps.size() - 1) / (now - taps.get(0)) * pace;
        ed.tempo(Math.round(bpm * 2) / 2.0, playing ? at - Math.floor(at / (60000 / bpm)) * (60000 / bpm) : song().timing.get(0)[0]);
        say("Tempo: " + number(song().timing.get(0)[1]) + " BPM from " + taps.size() + " taps");
    }
    private void tick(float pitch) { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), pitch, .7f)); }

    // ---------------------------------------------------------------- drawing

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        if (playing && sound != null) {
            sound.mix(x -> false);
            at = sound.time() - Config.now.delay * pace;
            if (at > last) {
                if (ticks) for (Note n : ed.notes()) if (n.time() > last && n.time() <= at && !n.kind().avoid()) { tick(1.5f); break; }
                if (clicks && Math.floor(song().beatAt(at)) > Math.floor(song().beatAt(last))) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_COW_BELL.value(), Math.floorMod((long) Math.floor(song().beatAt(at)), 4) == 0 ? 1.6f : 1.1f, .5f));
                for (int i = 0; i < held.length; i++) if (held[i] != null && at - held[i].time() > 220) { int k = ed.at(held[i].time(), i, 2); if (k >= 0) ed.stretch(k, ed.snap(at, snaps())); }
            }
            last = at;
            if (at > song().length + 500) play();
        }
        Ui.back(g, width, height);
        g.drawString(font, "Chart editor", 8, 9, Ui.TEXT, false);
        Part p = ed.part();
        String c = clock(at) + "   beat " + number(Math.round(song().beatAt(at) * 100) / 100.0) + "   " + p.notes.size() + " notes";
        g.drawString(font, c, (gx + cueX) / 2 - font.width(c) / 2, 9, Ui.SOFT, false);
        int gw = p.lanes * laneW;
        g.enableScissor(gx - 34, top, cueX + 66, bottom);
        g.fill(gx - 34, top, cueX + 66, bottom, 0xE60B0A14);
        // the music's shape
        for (int y = top; y < bottom; y++) {
            double t0 = ms(y), t1 = ms(y + 1);
            int i = (int) (t0 / 4), j = Math.max(i + 1, (int) (t1 / 4));
            float v = 0;
            for (int k = Math.max(0, i); k < Math.min(wave.length, j); k++) v = Math.max(v, wave[k]);
            if (v > .01f) { int w = (int) (v * 15); g.fill(gx - 18 - w, y, gx - 18 + w, y + 1, 0xFF4B4488); }
        }
        for (int l = 0; l < p.lanes; l++) if (l % 2 == 0) g.fill(gx + l * laneW, top, gx + (l + 1) * laneW, bottom, 0x12FFFFFF);
        double b0 = Math.ceil(song().beatAt(ms(top)) * snaps()) / snaps();
        for (int i = 0; i < 1200; i++) {
            double beat = b0 + i / (double) snaps(), y = line + (beat - song().beatAt(at)) * zoom;
            if (y > bottom) break;
            boolean whole = Math.abs(beat - Math.rint(beat)) < 1e-6, bar = whole && Math.floorMod((long) Math.rint(beat), 4) == 0;
            if (!whole && zoom / (double) snaps() < 4) continue;
            g.fill(gx, (int) y, gx + gw, (int) y + 1, bar ? 0x90FFFFFF : whole ? 0x50FFFFFF : 0x1EFFFFFF);
            if (bar) g.drawString(font, String.valueOf((long) Math.rint(beat) / 4 + 1), gx - 32, (int) y + 2, 0xFF6D6888, false);
        }
        for (int l = 0; l <= p.lanes; l++) g.fill(gx + l * laneW, top, gx + l * laneW + 1, bottom, 0x40FFFFFF);
        if (!Double.isNaN(selA)) { int a0 = (int) y(Math.min(selA, selB)), a1 = (int) y(Math.max(selA, selB)); g.fill(gx, a0 - 4, gx + gw, a1 + 4, 0x4035D6FF); }
        Styles pen = Styles.pen(g);
        double from = ms(top - 20), till = ms(bottom + 20), s = Math.min(laneW - 3, 22) / 2.0;
        int hot = lane(mx);
        if (hot >= 0 && my > top && my < bottom && !playing && !hasShiftDown()) { double y = y(ed.snap(ms(my), snaps())), x = gx + (hot + .5) * laneW; pen.rect(x - s, y - s * .6, x + s, y + s * .6, 0x50FFFFFF); }
        for (Note n : p.notes) {
            if (n.end() < from) continue;
            if (n.time() > till) break;
            double x = gx + (n.lane() + .5) * laneW, y = y(n.time());
            int col = Styles.tone(n, Highway.color(n.lane(), p.lanes)), past = playing && n.time() < at ? 0x90000000 : 0xFF000000;
            if (n.length() > 0) { double e = y(n.end()); pen.rect(x - s * .4, y, x + s * .4, e, 0xA0000000 | col); pen.rect(x - s * .4, e - 2, x + s * .4, e, 0xFFFFFFFF); }
            pen.rect(x - s, y - s * .6, x + s, y + s * .6, past | Highway.tint(col, .4f));
            pen.rect(x - s + 1.2, y - s * .6 + 1.2, x + s - 1.2, y + s * .6 - 1.2, past | col);
            if (n.kind() == Kind.NORMAL) pen.sign(x, y, s * .4, Performers.dir(n.lane(), p.lanes), 0xF0FFFFFF); else pen.badge(n.kind(), x, y, s * .52, 1);
        }
        for (Cue q : song().cues) {
            if (q.time() < from || q.time() > till) continue;
            int y = (int) y(q.time());
            g.fill(cueX, y, cueX + 4, y + 1, 0xFF000000 | Highway.GOLD);
            g.fill(cueX + 4, y - 5, cueX + 64, y + 5, 0xFF3A2F18);
            String name = q.type();
            for (Object[] e : EVENTS) if (e[1].equals(q.type())) name = (String) e[0];
            g.drawString(font, Ui.fit(q.type().equals("overlay") || q.type().equals("singer") || q.type().equals("text") || q.type().equals("section") ? q.text().isBlank() ? name : q.text() : name, 56), cueX + 6, y - 4, 0xFF000000 | Highway.GOLD, false);
        }
        g.flush();
        g.fill(gx - 34, line, cueX + 66, line + 1, 0xFF000000 | Highway.PINK);
        g.disableScissor();
        g.drawCenteredString(font, "Events", cueX + 34, top - 10, 0xFF7F79A3);
        // the whole song, to jump around in
        int by = bottom + 4, bw = width - 12, n = bw / 3;
        g.fill(6, by, width - 6, by + 11, 0xFF1B1830);
        int[] busy = new int[n];
        int most = 1;
        for (Note q : p.notes) { int i = (int) (q.time() / song().length * n); if (i >= 0 && i < n) most = Math.max(most, ++busy[i]); }
        for (int i = 0; i < n; i++) g.fill(6 + i * 3, by + 11 - busy[i] * 10 / most, 6 + i * 3 + 2, by + 11, 0xFF000000 | (i < at / song().length * n ? Highway.PINK : 0x5A5290));
        for (Cue q : song().cues) { int x = 6 + (int) (q.time() / song().length * bw); g.fill(x, by, x + 1, by + 2, 0xFF000000 | Highway.GOLD); }
        int px = 6 + (int) (Math.max(0, Math.min(1, at / song().length)) * bw);
        g.fill(px - 1, by - 2, px + 1, by + 13, 0xFFFFFFFF);
        long age = System.currentTimeMillis() - saidAt;
        if (age < 7000 || playing) g.drawCenteredString(font, Ui.fit(playing && age > 3000 ? "Tap your keys along with the music to write notes" : said, width - 400), width / 2 - 8, height - 17, 0xFF000000 | Highway.LIME);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        if (!helping) return;
        String[][] k = {{"Click", "put a note, or take one away"}, {"Drag down", "make it long"}, {"Right click", "turn it into the kind you picked"}, {"Wheel", "move (with Shift: small steps, Ctrl: zoom)"}, {"Space", "listen"}, {"Enter", "try it from here"}, {"Your keys or 1-9", "put a note at the pink line; while listening, write down what you tap"}, {"Up / Down", "one step"}, {"Page Up / Down", "one bar"}, {"Left / Right", "coarser or finer grid"}, {"Shift + drag", "select"}, {"Ctrl+C X V", "copy, cut, paste at the pink line"}, {"Delete", "remove the selected notes"}, {"Ctrl+Z / Ctrl+Y", "undo, redo"}, {"T", "tap the tempo"}, {"M", "mirror"}, {"Ctrl+S", "save"}};
        int w = Math.min(430, width - 20), h = k.length * 12 + 20, x = (width - w) / 2, y = Math.max(4, (height - h) / 2);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(0, 0, width, height, 0x90000000);
        g.fill(x, y, x + w, y + h, Ui.LINE); g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF1B1830);
        for (int i = 0; i < k.length; i++) { g.drawString(font, k[i][0], x + 10, y + 10 + i * 12, 0xFF000000 | Highway.CYAN, false); g.drawString(font, Ui.fit(k[i][1], w - 125), x + 115, y + 10 + i * 12, Ui.TEXT, false); }
        g.pose().popPose();
    }
    private static String clock(double ms) { boolean neg = ms < 0; ms = Math.abs(ms); return (neg ? "-" : "") + (int) (ms / 60000) + String.format(Locale.ROOT, ":%06.3f", ms / 1000 % 60); }

    /** for the check */
    Editing editing() { return ed; }
}
