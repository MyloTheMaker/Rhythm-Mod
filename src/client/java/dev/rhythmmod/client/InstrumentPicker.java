package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** All the instruments in a grid. */
final class InstrumentPicker extends AbstractWidget {
    static final int CELL = 19;
    private final Supplier<String> now;
    private final Consumer<String> pick;
    private final List<String> ids = List.copyOf(RhythmMod.INSTRUMENTS.keySet());
    private final int cols;
    InstrumentPicker(int x, int y, int w, int room, Supplier<String> now, Consumer<String> pick) { super(x, y, w, Math.max(1, Math.min(rows(w), room / CELL)) * CELL, Component.literal("Instrument")); this.now = now; this.pick = pick; cols = Math.max(1, w / CELL); int at = ids.indexOf(now.get()) / cols, see = height / CELL; row = Math.max(0, Math.min(rows(w) - see, at - see / 2)); }
    /** the first row in view: with 50 instruments small windows can't show them all */
    private int row;
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) { int see = height / CELL; if (!isMouseOver(mx, my) || rows(width) <= see) return false; row = Math.max(0, Math.min(rows(width) - see, row - (int) Math.signum(dy))); return true; }
    static int rows(int w) { int c = Math.max(1, w / CELL); return (RhythmMod.INSTRUMENTS.size() + c - 1) / c; }
    private int at(double mx, double my) { int c = (int) (mx - getX()) / CELL, r = (int) (my - getY()) / CELL + row, i = r * cols + c; return mx < getX() || my < getY() || c >= cols || i >= ids.size() ? -1 : i; }
    @Override protected void renderWidget(GuiGraphics g, int mx, int my, float p) {
        int hot = isHovered() ? at(mx, my) : -1;
        for (int i = 0; i < ids.size(); i++) {
            int x = getX() + i % cols * CELL, y = getY() + (i / cols - row) * CELL;
            if (y < getY() || y + CELL > getY() + height) continue;
            boolean on = ids.get(i).equals(now.get());
            g.fill(x, y, x + CELL - 1, y + CELL - 1, on ? 0xFF000000 | Highway.PINK : i == hot ? 0xFF000000 | Highway.CYAN : Ui.LINE);
            g.fill(x + 1, y + 1, x + CELL - 2, y + CELL - 2, on ? 0xFF4A2148 : 0xFF211D38);
            g.renderItem(new ItemStack(RhythmMod.INSTRUMENTS.get(ids.get(i))), x + 1, y + 1);
        }
        int all = rows(width), see = height / CELL;
        if (all > see) { int h = height * see / all, y = getY() + (height - h) * row / (all - see); g.fill(getX() + cols * CELL, y, getX() + cols * CELL + 2, y + h, 0xFF6A629B); }
        if (hot >= 0) g.renderTooltip(Minecraft.getInstance().font, new ItemStack(RhythmMod.INSTRUMENTS.get(ids.get(hot))).getHoverName(), mx, my);
    }
    @Override public void onClick(double mx, double my) { int i = at(mx, my); if (i >= 0) pick.accept(ids.get(i)); }
    @Override protected void updateWidgetNarration(NarrationElementOutput o) { defaultButtonNarrationText(o); }
}
