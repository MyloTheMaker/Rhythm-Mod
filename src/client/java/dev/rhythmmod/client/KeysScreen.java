package dev.rhythmmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class KeysScreen extends Screen {
    private final Screen from;
    private int lanes = 4, waiting = -1;
    KeysScreen(Screen from) { super(Component.literal("Keys")); this.from = from; }
    private static String name(int key) { return InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString(); }

    @Override protected void init() {
        addRenderableWidget(new Ui.Pick(width / 2 - 90, 40, 180, "Lanes", () -> String.valueOf(lanes), d -> { lanes = 4 + Ui.wrap(lanes - 4 + d, 6); waiting = -1; rebuildWidgets(); }));
        int w = Math.min(44, (width - 40) / lanes), x = width / 2 - w * lanes / 2;
        for (int i = 0; i < lanes; i++) { int k = i; addRenderableWidget(new Ui.Flat(x + i * w + 2, height / 2 - 20, w - 4, 40, waiting == i ? "..." : name(Config.now.keysFor(lanes)[i]), () -> { waiting = k; rebuildWidgets(); }).accent(Highway.color(i, lanes)).on(waiting == i)); }
        addRenderableWidget(new Ui.Flat(width / 2 - 104, height - 28, 100, 20, "Back to normal", () -> { Config.now.keys[lanes - 4] = new Config().keys[lanes - 4]; waiting = -1; rebuildWidgets(); }));
        addRenderableWidget(new Ui.Flat(width / 2 + 4, height - 28, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (waiting < 0 || key == GLFW.GLFW_KEY_ESCAPE) { if (waiting >= 0) { waiting = -1; rebuildWidgets(); return true; } return super.keyPressed(key, scan, mods); }
        if (key == GLFW.GLFW_KEY_UNKNOWN) return true;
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
        g.drawCenteredString(font, waiting >= 0 ? "Press a key for the bright one" : "Click a lane, then press its key", width / 2, height / 2 - 40, Ui.SOFT);
        g.drawCenteredString(font, lanes == 4 ? "The arrow keys always work too. Controllers work by themselves." : "Controllers work by themselves.", width / 2, height / 2 + 32, 0xFF7F79A3);
    }
}
