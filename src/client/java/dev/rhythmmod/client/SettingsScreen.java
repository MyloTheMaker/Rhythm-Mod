package dev.rhythmmod.client;

import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class SettingsScreen extends Screen {
    private final Screen from;
    private static final String[] LOOKS = {"lanes", "eq", "combo", "face", "score"}, LOOK_NAMES = {"Notes", "Equalizer", "Combo", "Singing face", "Battle bar"};
    SettingsScreen(Screen from) { super(Component.literal("Settings")); this.from = from; }

    private static String yes(boolean b) { return b ? "On" : "Off"; }
    private static int find(String[] a, String s) { for (int i = 0; i < a.length; i++) if (a[i].equals(s)) return i; return 0; }
    private static double step(double v, double by, double lo, double hi) { return Math.max(lo, Math.min(hi, Math.round((v + by) * 1000) / 1000.0)); }

    @Override protected void init() {
        Config c = Config.now;
        int w = Math.min(230, width / 2 - 16), a = width / 2 - w - 6, b = width / 2 + 6, y = 34, h = 19;
        addRenderableWidget(new Ui.Flat(a, y, w, 16, "Game style: " + Styles.now().name, () -> minecraft.setScreen(new StyleScreen(this))).accent(Highway.PINK)); y += h;
        addRenderableWidget(new Ui.Pick(a, y, w, "Notes look like", () -> new String[]{"Arrows", "Gems", "Hearts", "Bars"}[find(Highway.SKINS, c.skin)], d -> c.skin = Highway.SKINS[Ui.wrap(find(Highway.SKINS, c.skin) + d, 4)]));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Direction", () -> c.down ? "Coming down" : "Going up", d -> c.down = !c.down));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Highway", () -> c.tilt ? "Tilted away" : "Flat", d -> c.tilt = !c.tilt));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Note speed", () -> String.format(Locale.ROOT, "%.1fx", c.speed), d -> c.speed = step(c.speed, d * .1, .4, 4)));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Background", () -> Math.round(c.cover * 100) + "%", d -> c.cover = step(c.cover, d * .05, 0, 1)).tip("How dark it is behind the notes"));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Place", () -> c.center ? "Middle" : "Beside you", d -> c.center = !c.center).tip("Where the notes go when you play alone or in a band"));
        addRenderableWidget(new Ui.Flat(a, y += h, w, 16, "Keys...", () -> minecraft.setScreen(new KeysScreen(this))));
        addRenderableWidget(new Ui.Pick(a, y += h, w, "Botplay", () -> yes(c.botplay), d -> c.botplay = !c.botplay).tip("The mod plays the song for you, to watch or to learn it. Only when you play alone. You can also switch it with B while a song is paused."));
        y = 34;
        addRenderableWidget(new Ui.Pick(b, y, w, "Stage camera", () -> yes(c.camera), d -> c.camera = !c.camera).tip("Off: you keep your own view. It's always off in VR."));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Zoom on the beat", () -> yes(c.bump), d -> c.bump = !c.bump));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Can fail", () -> yes(c.fail), d -> c.fail = !c.fail).tip("On: miss too much and the song ends for you"));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Music", () -> Math.round(c.volume * 100) + "%", d -> c.volume = step(c.volume, d * .05, 0, 1)));
        addRenderableWidget(new Ui.Pick(b, y += h, w, "Sound delay", () -> Math.round(c.delay) + " ms", d -> c.delay = step(c.delay, d * 5, -200, 500)).tip("Bluetooth headphones play late. After a song, the results tell you what to set here."));
        addRenderableWidget(new Ui.Pick(b, y += h + 8, w, "LED hat", () -> yes(c.hat), d -> { c.hat = !c.hat; HatLink.set(c.hat); rebuildWidgets(); }).tip("Shows the song on your Magic Display hat. Needs a computer with Bluetooth, and Chrome or Edge."));
        if (c.hat) {
            addRenderableWidget(new Ui.Pick(b, y += h, w, "Hat shows", () -> LOOK_NAMES[find(LOOKS, c.hatLook)], d -> c.hatLook = LOOKS[Ui.wrap(find(LOOKS, c.hatLook) + d, LOOKS.length)]));
            addRenderableWidget(new Ui.Flat(b, y += h, w, 16, "Connect the hat...", () -> Util.getPlatform().openUri(HatLink.url())).accent(Highway.LIME).tip("Opens a page in your browser. Press Connect there, and keep it open while you play."));
        }
        addRenderableWidget(new Ui.Flat(width / 2 - 50, height - 28, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    @Override public void onClose() { Config.save(); minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawCenteredString(font, "Settings", width / 2, 14, Ui.TEXT);
        if (Config.now.hat) g.drawCenteredString(font, HatLink.status(), width / 2, height - 40, HatLink.linked() ? 0xFF000000 | Highway.LIME : Ui.SOFT);
    }
}
