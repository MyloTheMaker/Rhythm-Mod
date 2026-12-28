package dev.rhythmmod.client;

import dev.rhythmmod.Msg;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;

/** Everybody who's playing on this server. */
public class GroupsScreen extends Screen {
    private final Screen from;
    private ListTag list;
    private int ticks;
    GroupsScreen(Screen from) { super(Component.literal("Groups")); this.from = from; }
    void show(ListTag l) { if (l.equals(list)) return; list = l; rebuildWidgets(); }
    @Override public void tick() { if (ticks++ % 40 == 0) Session.send(Msg.of("list")); }
    @Override protected void init() {
        addRenderableWidget(new Ui.Flat(width / 2 - 50, height - 28, 100, 20, "Back", this::onClose));
        if (list != null) for (int i = 0; i < Math.min(list.size(), (height - 80) / 24); i++) {
            CompoundTag c = list.getCompound(i);
            int y = 38 + i * 24, x = width / 2 + 60, id = c.getInt("id");
            addRenderableWidget(new Ui.Flat(x, y + 2, 46, 16, "Join", () -> Session.send(Msg.of("join").with("id", id))).accent(Highway.LIME).enabled(!c.getBoolean("busy")));
            addRenderableWidget(new Ui.Flat(x + 50, y + 2, 46, 16, "Watch", () -> Session.send(Msg.of("join").with("id", id).with("watch", true))));
        }
    }
    @Override public void onClose() { minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawCenteredString(font, "Who's playing", width / 2, 16, Ui.TEXT);
        if (list == null || list.isEmpty()) { g.drawCenteredString(font, list == null ? "Looking..." : "Nobody right now. Start a battle or a band and invite someone!", width / 2, 50, Ui.SOFT); return; }
        for (int i = 0; i < Math.min(list.size(), (height - 80) / 24); i++) {
            CompoundTag c = list.getCompound(i);
            Ui.panel(g, width / 2 - 170, 38 + i * 24, 340, 20);
            g.drawString(font, Ui.fit(c.getString("host") + ": " + c.getString("song") + "  (" + switch (c.getString("mode")) { case "battle" -> "battle"; case "team" -> "band"; default -> "solo"; } + ", " + c.getInt("players") + ")", 218), width / 2 - 164, 44 + i * 24, Ui.TEXT, false);
        }
    }
}
