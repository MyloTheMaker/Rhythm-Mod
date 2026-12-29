package dev.rhythmmod.client;

import java.util.Locale;
import dev.rhythmmod.client.experimental.ExperimentalScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class SettingsScreen extends Screen {
    private final Screen from;
    SettingsScreen(Screen from) { super(Component.literal("Settings")); this.from = from; }

    private static String yes(boolean b) { return b ? "On" : "Off"; }
    private static int find(String[] a, String s) { for (int i = 0; i < a.length; i++) if (a[i].equals(s)) return i; return 0; }
    private static double step(double v, double by, double lo, double hi) { return Math.max(lo, Math.min(hi, Math.round((v + by) * 1000) / 1000.0)); }

    @Override protected void init() {
        Config c = Config.now;
        int w = Math.min(230, width / 2 - 16), a = width / 2 - w - 6, b = width / 2 + 6, y = 34, h = Math.min(19, (height - 66) / 10);
        addRenderableWidget(new Ui.Flat(a, y, w, 16, "Game style: " + Styles.now().name, () -> minecraft.setScreen(new StyleScreen(this))).accent(Highway.PINK)); y += h;
        addRenderableWidget(new Ui.Pick(a, y, w, "Notes look like", () -> new String[]{"Arrows", "Gems", "Hearts", "Bars"}[find(Highway.SKINS, c.skin)], d -> c.skin = Highway.SKINS[Ui.wrap(find(Highway.SKINS, c.skin) + d, 4)]));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Direction", () -> c.down ? "Coming down" : "Going up", d -> c.down = !c.down));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Highway", () -> c.tilt ? "Tilted away" : "Flat", d -> c.tilt = !c.tilt));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Note speed", () -> String.format(Locale.ROOT, "%.1fx", c.speed), d -> c.speed = step(c.speed, d * .1, .4, 4)));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Background", () -> Math.round(c.cover * 100) + "%", d -> c.cover = step(c.cover, d * .05, 0, 1)).tip("How dark it is behind the notes"));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Place", () -> c.center ? "Middle" : "Beside you", d -> c.center = !c.center).tip("Where the notes go when you play alone or in a band"));
        addRenderableWidget(new Ui.Flat(a, y += h, w, 16, "Keys and controllers...", () -> minecraft.setScreen(new KeysScreen(this))));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Botplay", () -> yes(c.botplay), d -> c.botplay = !c.botplay).tip("The mod plays the song for you, to watch or to learn it. Only when you play alone. You can also switch it with B while a song is paused."));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Double notes", () -> c.either ? "Either key" : "Both keys", d -> c.either = !c.either).tip("Either key: when notes come at the same time, one of their keys is enough. One of them is a normal note, the others are only an outline."));
        y = 34;
        addRenderableWidget(new Ui.Pick(b, y, w, "Stage camera", () -> yes(c.camera), d -> c.camera = !c.camera).tip("Off: you keep your own view. It's always off in VR."));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Zoom on the beat", () -> yes(c.bump), d -> c.bump = !c.bump));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Can fail", () -> yes(c.fail), d -> c.fail = !c.fail).tip("On: miss too much and the song ends for you"));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Music", () -> Math.round(c.volume * 100) + "%", d -> c.volume = step(c.volume, d * .05, 0, 1)));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Sound delay", () -> Math.round(c.delay) + " ms", d -> c.delay = Math.max(-200, Math.min(500, d > 0 ? Math.floor(Math.round(c.delay) / 5.0) * 5 + 5 : Math.ceil(Math.round(c.delay) / 5.0) * 5 - 5))).tip("Bluetooth headphones play late. After a song, the results tell you what to set here."));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Song effects", () -> new String[]{"Off", "Calm", "Full"}[c.effects], d -> c.effects = Ui.wrap(c.effects + d, 3)).tip("What songs from mods may do: flashes, shaking, spinning, overlays, transformations and speed changes. Calm leaves out everything that flashes or shakes. Pick Calm or Off if flashing lights are a problem for you."));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "ADOFAI levels", () -> new String[]{"Like other songs", "On your stage", "Original look"}[c.scene], d -> c.scene = Ui.wrap(c.scene + d, 3)).tip("Songs from A Dance of Fire and Ice. Original look: with their own path, camera, background, decorations and filters. On your stage: the same, but you see yourself behind it. Like other songs: in the game style you picked."));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Song previews", () -> yes(c.listen), d -> { c.listen = !c.listen; if (!c.listen) Preview.stop(); }).tip("Plays a bit of the song you click in the song menu"));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Sparks", () -> c.splash ? "Many" : "Few", d -> c.splash = !c.splash));
        addRenderableWidget(new Ui.Flat(b, y += h, w, 16, "Experimental...", () -> minecraft.setScreen(new ExperimentalScreen(this))).tip("Things that need more testing, like the LED hat"));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Main menu", () -> c.title ? "Encore" : "Minecraft", d -> c.title = !c.title).tip("What comes up when you start the game"));
        // nothing to see here
        String odd = Secret.says();
        int ow = font.width(odd) + 10;
        addRenderableWidget(new Ui.Flat(width - ow - 4, height - 18, ow, 14, odd, () -> { if (minecraft.level != null && !Session.on && !Session.loading && !Secret.ask()) rebuildWidgets(); }));
        addRenderableWidget(new Ui.Flat(width / 2 - 50, height - 28, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    @Override public void onClose() { Config.save(); minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawCenteredString(font, "Settings", width / 2, 14, Ui.TEXT);
    }
}
