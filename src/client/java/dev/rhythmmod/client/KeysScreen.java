package dev.rhythmmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rhythmmod.client.devices.Wii;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class KeysScreen extends Screen {
    private final Screen from;
    private int lanes = 4, waiting = -1;
    private boolean pad, wii;
    KeysScreen(Screen from) { this(from, 0); }
    /** which = keyboard, controller, Wii Remote */
    KeysScreen(Screen from, int which) { super(Component.literal("Keys")); this.from = from; pad = which > 0; wii = which == 2; }
    Screen from() { return from; }
    private int[] lane(int i) { return wii ? Wii.of(Wii.way(), lanes)[i] : Pad.of(lanes)[i]; }
    private static String name(int key) { return InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString(); }

    @Override protected void init() {
        Pad.catcher = pad && waiting >= 0 ? c -> {
            if (waiting < 0 || wii != c >= Pad.WII) return;
            if (waiting == 99) Config.now.padBoost = new int[]{c}; else if (wii) Wii.set(Wii.way(), lanes, waiting, c); else Pad.set(lanes, waiting, c);
            waiting = waiting + 1 < lanes ? waiting + 1 : -1;
            rebuildWidgets();
        } : null;
        String[] tabs = {"Keyboard", "Controller", "Wii Remote"};
        for (int i = 0; i < 3; i++) { int q = i; addRenderableWidget(new Ui.Flat(width / 2 - 153 + i * 103, 30, 100, 18, tabs[i], () -> { pad = q > 0; wii = q == 2; waiting = -1; rebuildWidgets(); }).accent(Highway.CYAN).on(q == (wii ? 2 : pad ? 1 : 0))); }
        addRenderableWidget(new Ui.Pick(width / 2 - 104, 54, 208, "Lanes", () -> String.valueOf(lanes), d -> { lanes = Ui.wrap(Math.max(0, lanes - 3) + d, 7); lanes = lanes == 0 ? 2 : lanes + 3; waiting = -1; rebuildWidgets(); }));
        int w = Math.min(66, (width - 40) / lanes), x = width / 2 - w * lanes / 2;
        for (int i = 0; i < lanes; i++) { int k = i; addRenderableWidget(new Ui.Flat(x + i * w + 2, height / 2 - 20, w - 4, 40, waiting == i ? "..." : pad ? names(lane(i)) : name(Config.now.keysFor(lanes)[i]), () -> { waiting = k; rebuildWidgets(); }).accent(Highway.color(i, lanes)).on(waiting == i)); }
        if (wii) {
            addRenderableWidget(new Ui.Flat(width / 2 - 104, height / 2 + 44, 102, 18, Wii.there() ? "Wii Remotes..." : "Connect one...", () -> minecraft.setScreen(new WiiScreen(this))).accent(Highway.LIME).on(!Wii.there()));
            addRenderableWidget(new Ui.Pick(width / 2 + 2, height / 2 + 45, 102, "Strum", () -> Config.now.strum ? "On" : "Off", d -> Config.now.strum = !Config.now.strum).tip("For guitar controllers: hold the notes and play them with the strum bar"));
        } else if (pad) {
            addRenderableWidget(new Ui.Flat(width / 2 - 104, height / 2 + 44, 102, 18, "Overdrive: " + (waiting == 99 ? "..." : names(Config.now.padBoost)), () -> { waiting = 99; rebuildWidgets(); }).accent(Highway.GOLD).on(waiting == 99));
            addRenderableWidget(new Ui.Pick(width / 2 + 2, height / 2 + 45, 102, "Strum", () -> Config.now.strum ? "On" : "Off", d -> Config.now.strum = !Config.now.strum).tip("For guitar controllers: hold the notes and play them with the strum bar"));
        }
        addRenderableWidget(new Ui.Flat(width / 2 - 104, height - 28, 100, 20, "Back to normal", () -> { if (wii) Wii.reset(Wii.way(), lanes); else if (pad) { Pad.reset(lanes); Config.now.padBoost = new Config().padBoost; } else if (lanes == 2) Config.now.two = new Config().two; else Config.now.keys[lanes - 4] = new Config().keys[lanes - 4]; waiting = -1; rebuildWidgets(); }));
        addRenderableWidget(new Ui.Flat(width / 2 + 4, height - 28, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    /** What a lane listens to: the numbers for unknown controllers only when there's nothing better. */
    private static String names(int[] c) { StringBuilder s = new StringBuilder(); int n = 0; for (int x : c) if ((x < Pad.RAW || x >= Pad.WII || c.length == 1) && n++ < 2) s.append(s.isEmpty() ? "" : " / ").append(Pad.brief(x)); return s.isEmpty() ? "-" : s.toString(); }
    @Override public void removed() { Pad.catcher = null; }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (waiting < 0 || key == GLFW.GLFW_KEY_ESCAPE) { if (waiting >= 0) { waiting = -1; rebuildWidgets(); return true; } return super.keyPressed(key, scan, mods); }
        if (key == GLFW.GLFW_KEY_UNKNOWN || pad) return true;
        int[] k = Config.now.keysFor(lanes);
        for (int i = 0; i < k.length; i++) if (k[i] == key) k[i] = k[waiting]; // two lanes can't share a key: swap them
        k[waiting] = key;
        waiting = waiting + 1 < lanes ? waiting + 1 : -1;
        rebuildWidgets();
        return true;
    }
    @Override public void onClose() { Config.save(); minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawCenteredString(font, "Keys", width / 2, 14, Ui.TEXT);
        g.drawCenteredString(font, waiting >= 0 ? pad ? "Press a button for the bright one" : "Press a key for the bright one" : "Click a lane, then press its " + (pad ? "button" : "key"), width / 2, height / 2 - 36, Ui.SOFT);
        if (pad) {
            boolean[] on = Pad.lanes(lanes);
            int w = Math.min(66, (width - 40) / lanes), x = width / 2 - w * lanes / 2;
            for (int i = 0; i < lanes; i++) g.fill(x + i * w + 2, height / 2 + 24, x + i * w + w - 2, height / 2 + 28, on[i] ? 0xFF000000 | Highway.color(i, lanes) : Ui.LINE);
            StringBuilder s = new StringBuilder();
            for (int c : wii && Wii.one() != null ? Wii.one().down() : Pad.down) s.append(s.isEmpty() ? "   pressed: " : ", ").append(Pad.called(c));
            g.drawCenteredString(font, Ui.fit(wii ? Wii.there() ? Wii.title() + ", " + Wii.way().title.toLowerCase() + s : "No Wii Remote connected" : Pad.there() ? Pad.controller() + s : "No controller found. Plug one in or connect it, any time.", width - 20), width / 2, height / 2 + 32, Pad.there() ? 0xFF000000 | Highway.LIME : 0xFF7F79A3);
        } else g.drawCenteredString(font, lanes == 4 ? "The arrow keys always work too." : lanes == 2 ? "The arrow keys work too, and so do your keys for four lanes: two for each side." : "", width / 2, height / 2 + 32, 0xFF7F79A3);
    }
}
