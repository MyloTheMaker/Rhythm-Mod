package dev.rhythmmod.client;

import dev.rhythmmod.song.Twists;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Changes for songs you know too well. Any number at once. */
public class TwistScreen extends Screen {
    private final Screen from;
    TwistScreen(Screen from) { super(Component.literal("Twists")); this.from = from; }

    @Override protected void init() {
        int y = 44, h = Math.min(24, (height - 84) / Twists.ALL.size()), w = Math.min(130, width / 3);
        for (Map.Entry<String, String[]> e : Twists.ALL.entrySet()) {
            boolean on = Config.now.twists.contains(e.getKey());
            addRenderableWidget(new Ui.Flat(12, y, w, h - 3, e.getValue()[0], () -> { if (!Config.now.twists.remove(e.getKey())) Config.now.twists.add(e.getKey()); rebuildWidgets(); }).accent(Twists.ALONE.contains(e.getKey()) ? Highway.PINK : Highway.CYAN).on(on));
            y += h;
        }
        addRenderableWidget(new Ui.Flat(width - 216, height - 28, 100, 20, "None of them", () -> { Config.now.twists.clear(); rebuildWidgets(); }).enabled(!Config.now.twists.isEmpty()));
        addRenderableWidget(new Ui.Flat(width - 108, height - 28, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    @Override public void onClose() { Config.save(); minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawString(font, "Twists", 12, 12, Ui.TEXT, false);
        g.drawString(font, Ui.fit("Turn on as many as you like. The pink ones change the notes, so they only work when you play alone.", width - 24), 12, 26, Ui.SOFT, false);
        int y = 44, h = Math.min(24, (height - 84) / Twists.ALL.size()), x = Math.min(130, width / 3) + 22;
        for (String[] e : Twists.ALL.values()) { g.drawString(font, Ui.fit(e[1], width - x - 8), x, y + (h - 10) / 2, Ui.TEXT, false); y += h; }
    }
}
