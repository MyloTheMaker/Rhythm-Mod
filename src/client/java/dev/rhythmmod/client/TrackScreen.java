package dev.rhythmmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rhythmmod.song.Level;
import dev.rhythmmod.song.Song;
import dev.rhythmmod.song.Track;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

/** Make a road for the planets: tile by tile, by tapping along, or out of a song's notes. Then give tiles cameras, filters, colours and pictures. */
public class TrackScreen extends Screen {
    /** One thing you can set about an event: a number in steps, one of a few, or words. */
    private record Knob(String name, String key, double step, double lo, double hi, String... of) {}
    private record Kind(String name, String json, Knob... knobs) {}
    private static final String[] EASES = {"Linear", "OutCubic", "InOutSine", "OutBack", "OutElastic", "OutBounce"}, COLORS = {"FFFFFF", "FF4A4A", "FF8A4A", "FFD34A", "4AE07A", "35D6FF", "4A8CFF", "A45CFF", "FF4FA3", "101121", "000000"};
    private static final Kind[] KINDS = {
        new Kind("Camera", "{\"eventType\":\"MoveCamera\",\"zoom\":200,\"rotation\":0,\"duration\":2,\"ease\":\"OutCubic\",\"angleOffset\":0}", new Knob("Zoom %", "zoom", 10, 20, 1500), new Knob("Turned", "rotation", 5, -720, 720), new Knob("Beats", "duration", .5, 0, 64), new Knob("How", "ease", 0, 0, 0, EASES)),
        new Kind("Filter", "{\"eventType\":\"SetFilter\",\"filter\":\"VHS\",\"enabled\":\"Enabled\",\"intensity\":70,\"disableOthers\":\"Disabled\",\"duration\":0,\"ease\":\"Linear\",\"angleOffset\":0}", new Knob("Which", "filter", 0, 0, 0, Level.FILTERS.toArray(String[]::new)), new Knob("Strength", "intensity", 10, 0, 200), new Knob("Beats", "duration", .5, 0, 64)),
        new Kind("Filters off", "{\"eventType\":\"SetFilter\",\"filter\":\"Grayscale\",\"enabled\":\"Disabled\",\"intensity\":0,\"disableOthers\":\"Enabled\",\"duration\":0,\"angleOffset\":0}"),
        new Kind("Flash", "{\"eventType\":\"Flash\",\"duration\":1,\"plane\":\"Background\",\"startColor\":\"FFFFFF\",\"startOpacity\":70,\"endColor\":\"FFFFFF\",\"endOpacity\":0,\"ease\":\"Linear\",\"angleOffset\":0}", new Knob("Colour", "startColor", 0, 0, 0, COLORS), new Knob("Strength", "startOpacity", 10, 10, 100), new Knob("Beats", "duration", .5, .5, 16), new Knob("Where", "plane", 0, 0, 0, "Background", "Foreground")),
        new Kind("Shake", "{\"eventType\":\"ShakeScreen\",\"duration\":2,\"strength\":100,\"intensity\":100,\"fadeOut\":\"Enabled\",\"angleOffset\":0}", new Knob("Strength", "strength", 10, 10, 400), new Knob("Beats", "duration", .5, .5, 32)),
        new Kind("Tile colour", "{\"eventType\":\"ColorTrack\",\"trackColorType\":\"Glow\",\"trackColor\":\"35D6FF\",\"secondaryTrackColor\":\"FF4FA3\",\"trackColorAnimDuration\":2,\"trackColorPulse\":\"Forward\",\"trackPulseLength\":10,\"trackStyle\":\"Neon\"}", new Knob("Colour", "trackColor", 0, 0, 0, COLORS), new Knob("And", "secondaryTrackColor", 0, 0, 0, COLORS), new Knob("Kind", "trackColorType", 0, 0, 0, "Single", "Stripes", "Glow", "Blink", "Switch", "Rainbow", "Volume"), new Knob("Look", "trackStyle", 0, 0, 0, "Standard", "Neon", "NeonLight", "Basic", "Minimal")),
        new Kind("Background", "{\"eventType\":\"CustomBackground\",\"color\":\"101121\",\"bgImage\":\"\",\"imageColor\":\"ffffff\",\"parallax\":[100,100],\"bgDisplayMode\":\"FitToScreen\",\"angleOffset\":0}", new Knob("Colour", "color", 0, 0, 0, "101121", "000000", "2A1240", "06223A", "3A1010", "10301C", "FFFFFF")),
        new Kind("Bloom", "{\"eventType\":\"Bloom\",\"enabled\":\"Enabled\",\"threshold\":45,\"intensity\":70,\"color\":\"ffffff\",\"duration\":1,\"ease\":\"Linear\",\"angleOffset\":0}", new Knob("Strength", "intensity", 10, 0, 300)),
        new Kind("Planet size", "{\"eventType\":\"ScalePlanets\",\"duration\":2,\"targetPlanet\":\"Both\",\"scale\":150,\"ease\":\"OutBack\",\"angleOffset\":0}", new Knob("Size %", "scale", 10, 20, 500), new Knob("Beats", "duration", .5, 0, 32)),
        new Kind("Text", "{\"eventType\":\"AddText\",\"decText\":\"Hello!\",\"position\":[0,1.8],\"relativeTo\":\"Tile\",\"scale\":[130,130],\"rotation\":0,\"color\":\"FFFFFF\",\"opacity\":100,\"depth\":-1}", new Knob("Text", "decText", 0, 0, 0), new Knob("Colour", "color", 0, 0, 0, COLORS), new Knob("Up", "position", .5, -8, 8), new Knob("Size %", "scale", 10, 20, 1000)),
        new Kind("Picture", "{\"eventType\":\"AddDecoration\",\"decorationImage\":\"star.png\",\"position\":[0,2.5],\"relativeTo\":\"Tile\",\"scale\":[100,100],\"rotation\":0,\"color\":\"FFFFFF\",\"opacity\":100,\"depth\":5}", new Knob("Which", "decorationImage", 0, 0, 0, java.util.Arrays.stream(Scene.OURS).map(s -> s + ".png").toArray(String[]::new)), new Knob("Colour", "color", 0, 0, 0, COLORS), new Knob("Up", "position", .5, -8, 8), new Knob("Size %", "scale", 10, 10, 1000))};
    private static int kind;
    private static JsonObject draft = JsonParser.parseString(KINDS[0].json).getAsJsonObject();

    private final EditorScreen from;
    private final List<SongPlayer.Track> tracks;
    private final Track road;
    private final JsonObject files;
    private Scene scene;
    private Session.Player p;
    private SongPlayer sound;
    private boolean playing, tapping, helping, moving;
    private final List<double[]> taps = new ArrayList<>();
    private double at, zoom = 1.6, eyeX, eyeY, tapFrom;
    private int sel = 1, right, top, bottom;
    private String said = "";
    private long saidAt;
    private Song song;

    TrackScreen(EditorScreen from, List<SongPlayer.Track> tracks) {
        super(Component.literal("Track"));
        this.from = from;
        this.tracks = tracks == null ? List.of() : tracks;
        song = from.editing().song;
        JsonObject o = from.road();
        boolean fresh = o == null || !o.has("level");
        road = new Track(fresh ? Track.lay(song, start(), Track.Plan.PLAIN) : o.getAsJsonObject("level"));
        files = fresh || !o.has("files") ? new JsonObject() : o.getAsJsonObject("files").deepCopy();
        road.dirty = fresh;
        if (fresh) say("Laid from " + from.editing().notes().size() + " notes. Click a tile, or press F1 for the keys");
    }
    /** The notes there are, or a few beats when there are none yet. */
    private List<double[]> start() {
        List<double[]> l = Track.beats(from.editing().part());
        if (l.size() < 3) { l = new ArrayList<>(); for (int i = 0; i < 4; i++) l.add(new double[]{from.editing().beat(Math.max(0, Math.ceil(song.beatAt(0))) + 4 + i), 0}); }
        return l;
    }
    private void say(String s) { said = s; saidAt = System.currentTimeMillis(); }
    private Level lv() { return road.now; }
    private double timeOf(int i) { return lv().time[Math.max(0, Math.min(lv().n - 1, i))]; }

    /** After every change: the drawing follows. */
    private void anew() {
        sel = Math.max(0, Math.min(lv().n - 1, sel));
        if (scene == null) { Scene.Raw r = Scene.read(holder(), from.entry().folder()); if (r != null) scene = new Scene(r); }
        else { Scene s = new Scene(lv(), scene); scene = s; }
        player();
    }
    private JsonObject holder() { JsonObject o = new JsonObject(); o.add("files", files); o.add("level", road.level); return o; }
    private void player() { p = Auto.of(Track.notes(lv(), "player", "Player", "launchpad")); p.scene = scene; p.run.update(at); p.run.combo = 0; }
    private void pick(int i, boolean go) { sel = Math.max(0, Math.min(lv().n - 1, i)); if (!playing) at = timeOf(sel); if (go) { eyeX = lv().x[sel]; eyeY = lv().y[sel]; } rebuildWidgets(); }
    private void changed() { anew(); pick(sel, false); }

    @Override protected void init() {
        if (scene == null) { anew(); at = timeOf(sel); eyeX = lv().x[sel]; eyeY = lv().y[sel]; }
        if (sound == null) sound = new SongPlayer(tracks, Math.max(0, at), 1);
        int rw = Math.max(130, Math.min(170, width * 3 / 10)), x = width - rw - 6, y = 24, h = Math.max(14, Math.min(18, (height - 60) / 17)), q = (rw - 9) / 4, half = (rw - 4) / 2;
        right = x - 6; top = 24; bottom = height - 44;
        addRenderableWidget(new Ui.Pick(x, y, rw, "Tile", () -> sel + " of " + (lv().n - 1), d -> pick(sel + d, true)).tip("Left and right arrows, or click one")); y += h;
        addRenderableWidget(new Ui.Pick(x, y, rw, "Lasts", () -> num(length()) + (length() == 1 ? " beat" : " beats"), this::longer).tip("How long until the next tile. The road behind it swings round. With Shift: small steps")); y += h;
        String[] n = {"1", "3/4", "1/2", "1/4"}; double[] b = {1, .75, .5, .25};
        for (int i = 0; i < 4; i++) { double v = b[i]; addRenderableWidget(new Ui.Flat(x + i * (q + 3), y, q, h - 2, n[i], () -> next(v)).accent(Highway.LIME).tip("The next tile, " + n[i] + " of a beat from here")); } y += h;
        addRenderableWidget(new Ui.Flat(x, y, half, h - 2, "Twirl", () -> { road.toggle(sel, "Twirl"); changed(); }).accent(0xA45CFF).on(road.has(sel, "Twirl") != null).tip("T: turn the other way round from here. The rest of the road is mirrored, so the timing stays"));
        addRenderableWidget(new Ui.Flat(x + half + 4, y, half, h - 2, "Midspin", () -> { if (sel > 0 && sel < lv().n - 1 && !lv().mid[sel]) { road.add(sel, 999); changed(); } }).tip("Tab: hop straight back from here")); y += h;
        addRenderableWidget(new Ui.Flat(x, y, half, h - 2, "Faster x2", () -> speed(2)).accent(Highway.RED).tip("The planets go twice as fast from here on"));
        addRenderableWidget(new Ui.Flat(x + half + 4, y, half, h - 2, "Slower /2", () -> speed(.5)).accent(0x4A9BFF).tip("Half as fast from here on. After a Faster, this one takes it back")); y += h;
        addRenderableWidget(new Ui.Pick(x, y, rw, "Wait", () -> { JsonObject o = road.has(sel, "Pause"); return o == null ? "-" : num(o.get("duration").getAsDouble()) + " beats"; }, d -> { JsonObject o = road.has(sel, "Pause"); double v = Math.max(0, (o == null ? 0 : o.get("duration").getAsDouble()) + d); if (o != null) road.drop(o); if (v > 0) { JsonObject a = Track.event(sel, "Pause"); a.addProperty("duration", v); road.put(a); } changed(); }).tip("Stand here for a while")); y += h;
        addRenderableWidget(new Ui.Pick(x, y, rw, "Planets", () -> lv().three[sel] ? "3 from here" : "2 from here", d -> { boolean three = lv().three[sel]; JsonObject o = road.has(sel, "MultiPlanet"); if (o != null) road.drop(o); JsonObject a = Track.event(sel, "MultiPlanet"); a.addProperty("planets", three ? "TwoPlanets" : "ThreePlanets"); road.put(a); changed(); })); y += h + 4;

        Kind k = KINDS[kind];
        addRenderableWidget(new Ui.Pick(x, y, rw, "Add", () -> KINDS[kind].name, d -> { kind = Ui.wrap(kind + d, KINDS.length); draft = JsonParser.parseString(KINDS[kind].json).getAsJsonObject(); rebuildWidgets(); })); y += h;
        for (Knob o : k.knobs) {
            if (o.key.equals("decText")) { EditBox e = addRenderableWidget(new EditBox(font, x + 1, y, rw - 2, h - 3, Component.literal(o.name))); e.setMaxLength(100); e.setValue(draft.get(o.key).getAsString()); e.setResponder(v -> draft.addProperty(o.key, v)); }
            else addRenderableWidget(new Ui.Pick(x, y, rw, o.name, () -> show(o), d -> turn(o, d)));
            y += h;
        }
        addRenderableWidget(new Ui.Flat(x, y, rw, h - 2, "Put it on tile " + sel, this::put).accent(Highway.GOLD).on(true)); y += h + 2;
        List<JsonObject> has = road.events(sel).stream().filter(e -> !type(e).matches("Twirl|Pause|MultiPlanet")).toList();
        for (JsonObject e : has) { if (y > height - 40) break; addRenderableWidget(new Ui.Flat(x, y, rw, h - 3, "x  " + name(e), () -> { road.drop(e); changed(); }).accent(Highway.RED).tip("Take it off this tile")); y += h - 1; }

        int by = height - 22;
        addRenderableWidget(new Ui.Flat(6, by, 54, 18, playing ? "Pause" : "Watch", this::play).accent(Highway.LIME).on(playing).tip("Space"));
        addRenderableWidget(new Ui.Flat(63, by, 48, 18, "Tap it", this::tap).accent(Highway.PINK).on(tapping).tip("Plays the music from this tile. Press any key along with it: every press is a tile. Space when you're done"));
        addRenderableWidget(new Ui.Flat(114, by, 44, 18, "Try it", this::test).accent(Highway.PINK).tip("Play it yourself from here. Enter does the same"));
        addRenderableWidget(new Ui.Flat(161, by, 38, 18, "Undo", () -> { say(road.undo() ? "Undone" : "Nothing to undo"); changed(); }).tip("Ctrl+Z"));
        addRenderableWidget(new Ui.Flat(202, by, 38, 18, "Redo", () -> { say(road.redo() ? "Done again" : "Nothing to redo"); changed(); }).tip("Ctrl+Y"));
        addRenderableWidget(new Ui.Flat(243, by, 34, 18, "Keys", () -> helping = !helping).tip("F1"));
        addRenderableWidget(new Ui.Flat(width - 64, by, 58, 18, "Done", this::onClose).accent(Highway.LIME).on(true).tip("Back to the chart editor. Save there"));
    }
    private static String type(JsonObject e) { return e.get("eventType").getAsString(); }
    private static String num(double v) { return String.format(Locale.ROOT, "%.3f", v).replaceAll("0+$", "").replaceAll("\\.$", ""); }
    private static String name(JsonObject e) {
        String t = type(e);
        if (t.equals("SetSpeed")) return "Speed " + (e.has("speedType") && e.get("speedType").getAsString().equals("Multiplier") ? "x" + num(e.get("bpmMultiplier").getAsDouble()) : num(e.get("beatsPerMinute").getAsDouble()) + " BPM");
        if (t.equals("SetFilter")) return e.get("enabled").getAsString().equals("Disabled") ? "Filters off" : "Filter: " + e.get("filter").getAsString();
        if (t.equals("AddText")) return "\"" + e.get("decText").getAsString() + "\"";
        for (Kind k : KINDS) if (k.json.contains("\"" + t + "\"")) return k.name;
        return t;
    }
    private static String show(Knob o) { JsonElement v = draft.get(o.key); if (v.isJsonArray()) return num(v.getAsJsonArray().get(o.key.equals("position") ? 1 : 0).getAsDouble()); return o.of.length > 0 ? v.getAsString().replace(".png", "") : num(v.getAsDouble()); }
    private static void turn(Knob o, int d) {
        if (o.of.length > 0) { draft.addProperty(o.key, o.of[Ui.wrap(List.of(o.of).indexOf(draft.get(o.key).getAsString()) + d, o.of.length)]); return; }
        JsonElement v = draft.get(o.key);
        boolean two = v.isJsonArray(), up = o.key.equals("position");
        double n = Math.max(o.lo, Math.min(o.hi, (two ? v.getAsJsonArray().get(up ? 1 : 0).getAsDouble() : v.getAsDouble()) + d * o.step * (hasShiftDown() ? 5 : 1)));
        if (!two) { draft.addProperty(o.key, n); return; }
        JsonArray a = new JsonArray(); a.add(up ? v.getAsJsonArray().get(0).getAsDouble() : n); a.add(n);
        draft.add(o.key, a);
    }
    private void put() {
        JsonObject a = Track.event(sel, type(draft));
        draft.entrySet().forEach(e -> { if (!e.getKey().equals("eventType")) a.add(e.getKey(), e.getValue().deepCopy()); });
        if (a.has("endColor")) a.add("endColor", a.get("startColor"));
        if (a.has("decorationImage")) {
            String f = a.get("decorationImage").getAsString();
            if (!files.has(f)) { files.addProperty(f, "builtin/" + f.replace(".png", "")); if (scene != null) scene.close(); scene = null; }
        }
        road.put(a);
        say(KINDS[kind].name + " on tile " + sel);
        changed();
    }

    // ---------------------------------------------------------------- the road

    private double length() { if (sel >= lv().n - 1) return 0; return Math.round((lv().time[sel + 1] - lv().time[sel]) * lv().bpm[sel] / 60000 * 1000) / 1000.0; }
    private void longer(int d) {
        if (sel <= 0 || sel >= lv().n - 1 || lv().mid[sel]) return;
        JsonObject w = road.has(sel, "Pause");
        double was = length() - (w == null ? 0 : w.get("duration").getAsDouble()), now = Math.max(.083, Math.min(2, was + d * (hasShiftDown() ? 1 / 12.0 : .25)));
        road.swing(sel, (now - was) * 180 * (lv().cw[sel] ? -1 : 1));
        changed();
    }
    private void next(double beats) { sel = road.addBeats(sel, beats); anew(); pick(sel, true); tick(1.2f); }
    private void way(double a) { sel = road.add(sel, a); anew(); pick(sel, true); tick(1.2f); }
    private void speed(double f) {
        if (sel <= 0) return;
        JsonObject o = road.has(sel, "SetSpeed");
        double v = f;
        if (o != null) { v = (o.has("speedType") && o.get("speedType").getAsString().equals("Multiplier") ? o.get("bpmMultiplier").getAsDouble() : lv().bpm[sel] / lv().bpm[sel - 1]) * f; road.drop(o); }
        if (Math.abs(v - 1) > .001) { JsonObject a = Track.event(sel, "SetSpeed"); a.addProperty("speedType", "Multiplier"); a.addProperty("bpmMultiplier", v); a.addProperty("beatsPerMinute", 100); a.addProperty("angleOffset", 0); road.put(a); }
        changed();
    }
    private void tick(float pitch) { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), pitch, .7f)); }

    private void play() {
        if (sound == null) return;
        if (tapping) { finish(); return; }
        playing = !playing;
        if (playing) { player(); sound.seek(Math.max(0, at)); sound.play(); } else { sound.pause(); sel = Math.min(lv().n - 1, Math.max(1, lv().on(at))); at = timeOf(sel); eyeX = lv().x[sel]; eyeY = lv().y[sel]; }
        rebuildWidgets();
    }
    private void tap() {
        if (tapping) { finish(); return; }
        if (playing) play();
        taps.clear();
        tapFrom = timeOf(sel);
        at = Math.max(0, tapFrom - 2000);
        tapping = playing = true;
        player();
        sound.seek(at); sound.play();
        say("Press any key on every note. Space when you're done");
        rebuildWidgets();
    }
    /** Lays the road anew with what was tapped, on the nearest quarter of a beat. What lies before stays, and so does the rest once the tapping stops. */
    private void finish() {
        sound.pause();
        double end = at;
        playing = tapping = false;
        if (!taps.isEmpty()) {
            List<double[]> l = new ArrayList<>();
            double a = taps.get(0)[0];
            for (double[] q : Track.beats(Track.notes(lv(), "p", "P", "piano"))) if (q[0] < a - 60 || q[0] > end) l.add(q);
            for (double[] q : taps) l.add(new double[]{from.editing().snap(q[0], 4), 0});
            l.sort(java.util.Comparator.comparingDouble(q -> q[0]));
            for (int i = l.size() - 1; i > 0; i--) if (l.get(i)[0] - l.get(i - 1)[0] < 35) l.remove(i);
            if (l.size() > 2) { road.again(song, l); say(taps.size() + " tiles from your taps"); }
            sel = Track.near(lv(), a);
        }
        anew();
        pick(sel, true);
    }
    private void hand() { if (road.dirty) { from.take(road.level.deepCopy(), files.deepCopy()); road.dirty = false; } }
    private void test() { if (tapping) finish(); if (playing) play(); hand(); from.test(Math.max(0, timeOf(sel) - 1)); EditorScreen.back = this; }
    @Override public void onClose() { if (tapping) finish(); hand(); minecraft.setScreen(from); }
    @Override public void removed() { playing = tapping = false; if (sound != null) sound.close(); sound = null; if (scene != null) scene.close(); scene = null; }
    @Override public boolean isPauseScreen() { return false; }

    // ---------------------------------------------------------------- mouse and keys

    private boolean view(double mx, double my) { return mx > 6 && mx < right && my > top && my < bottom; }
    private boolean bar(double my) { return my > bottom + 3 && my < bottom + 17; }
    @Override public boolean mouseClicked(double mx, double my, int b) {
        if (helping) { helping = false; return true; }
        if (super.mouseClicked(mx, my, b)) return true;
        setFocused(null);
        if (bar(my) && !tapping) { double t = (mx - 6) / (width - 12) * song.length; if (playing) { at = t; sound.seek(t); sound.play(); player(); } else pick(Track.near(lv(), t), true); return true; }
        if (!view(mx, my) || scene == null || playing) return false;
        double[] w = scene.spot(mx, my);
        int best = -1;
        double d = .7;
        for (int i = 0; i < lv().n; i++) { if (lv().mid[i]) continue; double q = Math.hypot(lv().tileX(i) - w[0], lv().tileY(i) - w[1]); if (q < d) { d = q; best = i; } }
        if (best >= 0) { pick(best, false); tick(1); } else moving = true;
        return true;
    }
    @Override public boolean mouseDragged(double mx, double my, int b, double dx, double dy) { if (moving && scene != null) { double u = scene.at(0)[2]; eyeX -= dx / u; eyeY += dy / u; return true; } return super.mouseDragged(mx, my, b, dx, dy); }
    @Override public boolean mouseReleased(double mx, double my, int b) { moving = false; return super.mouseReleased(mx, my, b); }
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) { if (super.mouseScrolled(mx, my, dx, dy)) return true; if (!view(mx, my)) return false; zoom = Math.max(.5, Math.min(12, zoom * (dy > 0 ? .85 : 1.18))); return true; }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_F1) { helping = !helping; return true; }
        if (key == GLFW.GLFW_KEY_ESCAPE) { if (helping) helping = false; else if (getFocused() instanceof EditBox) setFocused(null); else if (playing) play(); else onClose(); return true; }
        if (getFocused() instanceof EditBox) { if (key == GLFW.GLFW_KEY_ENTER) { setFocused(null); return true; } return super.keyPressed(key, scan, mods); }
        if (key == GLFW.GLFW_KEY_SPACE) { play(); return true; }
        if (tapping) { double t = sound.time() - Config.now.delay; if (t >= tapFrom - 200) { taps.add(new double[]{t}); tick(1.4f); } return true; }
        if (hasControlDown()) { if (key == GLFW.GLFW_KEY_Z) { say(road.undo() ? "Undone" : "Nothing to undo"); changed(); return true; } if (key == GLFW.GLFW_KEY_Y) { say(road.redo() ? "Done again" : "Nothing to redo"); changed(); return true; } return super.keyPressed(key, scan, mods); }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { test(); return true; }
        if (playing) return super.keyPressed(key, scan, mods);
        switch (key) {
            case GLFW.GLFW_KEY_D -> way(0);
            case GLFW.GLFW_KEY_E -> way(45);
            case GLFW.GLFW_KEY_W -> way(90);
            case GLFW.GLFW_KEY_Q -> way(135);
            case GLFW.GLFW_KEY_A -> way(180);
            case GLFW.GLFW_KEY_Z -> way(225);
            case GLFW.GLFW_KEY_X -> way(270);
            case GLFW.GLFW_KEY_C -> way(315);
            case GLFW.GLFW_KEY_1 -> next(1);
            case GLFW.GLFW_KEY_2 -> next(.5);
            case GLFW.GLFW_KEY_3 -> next(1 / 3.0);
            case GLFW.GLFW_KEY_4 -> next(.25);
            case GLFW.GLFW_KEY_LEFT -> pick(sel - 1, true);
            case GLFW.GLFW_KEY_RIGHT -> pick(sel + 1, true);
            case GLFW.GLFW_KEY_HOME -> pick(1, true);
            case GLFW.GLFW_KEY_END -> pick(lv().n - 1, true);
            case GLFW.GLFW_KEY_T -> { road.toggle(sel, "Twirl"); changed(); }
            case GLFW.GLFW_KEY_TAB -> { if (sel > 0 && sel < lv().n - 1 && !lv().mid[sel]) { road.add(sel, 999); changed(); } }
            case GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE -> { int was = sel; road.remove(sel); sel = key == GLFW.GLFW_KEY_BACKSPACE ? was - 1 : was; anew(); pick(Math.max(1, sel), true); }
            default -> { return super.keyPressed(key, scan, mods); }
        }
        return true;
    }

    // ---------------------------------------------------------------- drawing

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        Ui.back(g, width, height);
        if (playing && sound != null) {
            sound.mix(x -> false);
            double was = at;
            at = sound.time() - Config.now.delay;
            if (!tapping) { Auto.play(p, at); for (var n : p.part.notes) if (n.time() > was && n.time() <= at) { tick(1.5f); break; } }
            if (at > song.length + 300) play();
        }
        g.drawString(font, "Track", 8, 9, Ui.TEXT, false);
        String c = lv().n - 1 + " tiles   " + num(Math.round(song.beatAt(at) * 100) / 100.0) + " beats in   " + num(Math.round(lv().bpm[Math.min(lv().n - 1, sel)] * 10) / 10.0) + " BPM here";
        g.drawString(font, Ui.fit(c, right - 60), right - Math.min(right - 60, font.width(c)), 9, Ui.SOFT, false);
        g.enableScissor(6, top, right, bottom);
        g.fill(6, top, right, bottom, 0xFF0B0A14);
        if (scene != null) {
            double[] want = {eyeX, eyeY, zoom};
            if (playing && tapping) { int i = lv().on(at); want[0] = lv().x[i]; want[1] = lv().y[i]; }
            scene.eye = playing && !tapping ? null : want;
            scene.draw(g, p, at, 6, top, right, bottom);
            if (!playing) {
                double[] s = scene.at(sel);
                Styles pen = Styles.pen(g);
                double r = s[2] * (.42 + .03 * Math.sin(System.nanoTime() / 2e8));
                pen.circle(s[0], s[1], r, Math.max(1.5, s[2] * .06), 0xFFFFFFFF);
                for (int i = 1; i < lv().n; i++) if (!road.now.mid[i] && busy(i)) { double[] q = scene.at(i); if (q[0] > 6 && q[0] < right && q[1] > top && q[1] < bottom) pen.oval(q[0], q[1] - q[2] * .3, Math.max(1.5, q[2] * .07), Math.max(1.5, q[2] * .07), 0xFF000000 | Highway.GOLD); }
                g.flush();
            }
        }
        g.disableScissor();
        if (tapping) g.drawCenteredString(font, at < tapFrom ? "Get ready... " + (int) Math.ceil((tapFrom - at) / 1000) : taps.size() + " taps", (6 + right) / 2, top + 8, 0xFF000000 | Highway.PINK);
        int by = bottom + 5, bw = width - 12, n = bw / 3;
        g.fill(6, by, width - 6, by + 11, 0xFF1B1830);
        int[] count = new int[n];
        int most = 1;
        for (int i = 1; i < lv().n; i++) { int q = (int) (lv().time[i] / song.length * n); if (q >= 0 && q < n) most = Math.max(most, ++count[q]); }
        for (int i = 0; i < n; i++) g.fill(6 + i * 3, by + 11 - count[i] * 10 / most, 6 + i * 3 + 2, by + 11, 0xFF000000 | (i < at / song.length * n ? 0xFF8A4A : 0x5A5290));
        for (JsonElement e : road.actions()) { JsonObject o = e.getAsJsonObject(); if (type(o).matches("Twirl|Pause|SetSpeed|MultiPlanet|Hold")) continue; int q = 6 + (int) (timeOf(o.get("floor").getAsInt()) / song.length * bw); g.fill(q, by, q + 1, by + 2, 0xFF000000 | Highway.GOLD); }
        int px = 6 + (int) (Math.max(0, Math.min(1, at / song.length)) * bw);
        g.fill(px - 1, by - 2, px + 1, by + 13, 0xFFFFFFFF);
        if (System.currentTimeMillis() - saidAt < 7000) g.drawString(font, Ui.fit(said, width - 360), 284, height - 17, 0xFF000000 | Highway.LIME, false);
    }
    private java.util.BitSet marks = new java.util.BitSet();
    private Level marked;
    private boolean busy(int i) { if (marked != lv()) { marked = lv(); marks.clear(); for (JsonElement e : road.actions()) if (!type(e.getAsJsonObject()).matches("Twirl|Pause|SetSpeed|MultiPlanet|Hold|Checkpoint")) marks.set(Math.max(0, e.getAsJsonObject().get("floor").getAsInt())); } return marks.get(i); }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        if (!helping) return;
        String[][] k = {{"Click", "pick a tile"}, {"Drag, wheel", "look around, closer or further away"}, {"D E W Q A Z X C", "the next tile, in that direction (as in the original game)"}, {"1 2 3 4", "the next tile after 1, 1/2, 1/3 or 1/4 of a beat"}, {"Left / Right", "the tile before or after"}, {"Backspace", "take the tile away and go back one"}, {"Delete", "take the tile away and stay"}, {"T", "twirl: turn the other way round"}, {"Tab", "midspin: hop straight back"}, {"Space", "watch it"}, {"Enter", "try it from here"}, {"Ctrl+Z, Ctrl+Y", "undo and redo"}, {"Gold dots", "tiles where something happens"}};
        int w = Math.min(430, width - 20), h = k.length * 12 + 20, x = (width - w) / 2, y = Math.max(4, (height - h) / 2);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(0, 0, width, height, 0x90000000);
        g.fill(x, y, x + w, y + h, Ui.LINE); g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF1B1830);
        for (int i = 0; i < k.length; i++) { g.drawString(font, k[i][0], x + 10, y + 10 + i * 12, 0xFF000000 | Highway.CYAN, false); g.drawString(font, Ui.fit(k[i][1], w - 125), x + 115, y + 10 + i * 12, Ui.TEXT, false); }
        g.pose().popPose();
    }

    /** for the check */
    Track road() { return road; }
    int picked() { return sel; }
}
