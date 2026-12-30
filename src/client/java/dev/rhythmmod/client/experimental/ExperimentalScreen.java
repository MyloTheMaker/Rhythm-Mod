package dev.rhythmmod.client.experimental;

import dev.rhythmmod.client.Config;
import dev.rhythmmod.client.Highway;
import dev.rhythmmod.client.Ui;
import dev.rhythmmod.client.devices.KeyLights;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Things that work on paper but haven't been tried on enough real hardware yet. All off until you turn them on. */
public class ExperimentalScreen extends Screen {
    private static final String[] LOOKS = {"lanes", "eq", "combo", "face", "score"}, NAMES = {"Notes", "Equalizer", "Combo", "Singing face", "Battle bar"};
    private final Screen from;
    private int lights;
    public ExperimentalScreen(Screen from) { super(Component.literal("Experimental")); this.from = from; }
    private static int look() { for (int i = 0; i < LOOKS.length; i++) if (LOOKS[i].equals(Config.now.hatLook)) return i; return 0; }

    @Override protected void init() {
        Config c = Config.now;
        int w = Math.min(260, width - 24), x = width / 2 - w / 2, y = 84;
        addRenderableWidget(new Ui.Pick(x, y, w, "LED hat", () -> c.hat ? "On" : "Off", d -> { c.hat = !c.hat; HatLink.set(c.hat); rebuildWidgets(); }).tip("Shows the song on your Magic Display hat. Needs a computer with Bluetooth, and Chrome or Edge."));
        if (c.hat) {
            addRenderableWidget(new Ui.Pick(x, y + 20, w, "Hat shows", () -> NAMES[look()], d -> c.hatLook = LOOKS[Ui.wrap(look() + d, LOOKS.length)]));
            addRenderableWidget(new Ui.Flat(x, y + 40, w, 18, "Connect the hat...", () -> Util.getPlatform().openUri(HatLink.url())).accent(Highway.LIME).tip("Opens a page in your browser. Press Connect there, and keep it open while you play."));
        }
        int q = y + (c.hat ? 84 : 26);
        addRenderableWidget(new Ui.Pick(x, q, w, "Keyboard lights", () -> c.keyLights ? "On" : "Off", d -> { c.keyLights = !c.keyLights; KeyLights.set(c.keyLights); }).tip("For RGB keyboards: your keys light up in their colours, and hits ripple over the rest. Works with Razer Synapse, Logitech G HUB, and OpenRGB for every other brand."));
        lights = q + 22;
        addRenderableWidget(new Ui.Flat(width / 2 - 50, height - 28, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    @Override public void onClose() { Config.save(); minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawCenteredString(font, "Experimental", width / 2, 14, Ui.TEXT);
        int y = 34;
        for (var l : font.split(Component.literal("These haven't been tried on enough real hardware yet, so they may not work for you. Everything here is off until you turn it on."), Math.min(300, width - 24))) { g.drawCenteredString(font, l, width / 2, y, Ui.SOFT); y += 11; }
        if (Config.now.keyLights) { y = lights; for (var l : font.split(Component.literal(KeyLights.status()), Math.min(300, width - 24))) { g.drawCenteredString(font, l, width / 2, y, KeyLights.linked() ? 0xFF000000 | Highway.LIME : Ui.SOFT); y += 10; } }
        if (Config.now.hat) g.drawCenteredString(font, HatLink.status(), width / 2, 150, HatLink.linked() ? 0xFF000000 | Highway.LIME : Ui.SOFT);
    }
}
