package dev.rhythmmod.client;

import java.util.function.IntConsumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** The look of the mod's own menus. */
public final class Ui {
    public static final int INK = 0xFF14121F, PANEL = 0xE61B1830, LINE = 0xFF3A3560, TEXT = 0xFFF2F0FF, SOFT = 0xFFA9A4C8;

    public static void back(GuiGraphics g, int w, int h) {
        g.fillGradient(0, 0, w, h, 0xE8181233, 0xF2090812);
        double t = System.nanoTime() / 1e9;
        int[] c = {Highway.PINK, Highway.CYAN, Highway.LIME, Highway.RED};
        // slow lights behind everything
        Glow.begin(g);
        for (int i = 0; i < 4; i++) Glow.spot(w * (.5 + .46 * Math.sin(t * .11 + i * 1.7)), h * (.5 + .5 * Math.cos(t * .083 + i * 2.3)), h * .75, c[i], .1);
        Glow.end();
        for (int i = 0; i < 4; i++) g.fill(w * i / 4, 0, w * (i + 1) / 4, 2, 0xFF000000 | c[i]);
    }
    public static void panel(GuiGraphics g, int x, int y, int w, int h) { g.fill(x, y, x + w, y + h, LINE); g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL); }
    public static String fit(String s, int w) { Font f = Minecraft.getInstance().font; return f.width(s) <= w ? s : f.plainSubstrByWidth(s, Math.max(0, w - f.width("..."))) + "..."; }

    public static class Flat extends Button {
        int accent = Highway.CYAN;
        boolean on;
        public Flat(int x, int y, int w, int h, String text, Runnable r) { super(x, y, w, h, Component.literal(text), b -> r.run(), DEFAULT_NARRATION); }
        public Flat accent(int c) { accent = c; return this; }
        public Flat on(boolean b) { on = b; return this; }
        public Flat tip(String s) { setTooltip(Tooltip.create(Component.literal(s))); return this; }
        public Flat enabled(boolean b) { active = b; return this; }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float p) {
            boolean hot = isHoveredOrFocused() && active;
            int x = getX(), y = getY(), w = width, h = height;
            g.fill(x, y, x + w, y + h, !active ? 0xFF262338 : on ? 0xFF000000 | accent : hot ? 0xFF000000 | Highway.tint(accent, .75f) : LINE);
            if (!on) g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, hot ? 0xFF3A3360 : 0xFF2A2546, hot ? 0xFF2A2548 : 0xFF1D1932);
            else g.fillGradient(x, y, x + w, y + h, active ? 0x40FFFFFF : 0, 0x18000000);
            Font f = Minecraft.getInstance().font;
            String s = fit(getMessage().getString(), w - 4);
            g.drawString(f, s, x + (w - f.width(s)) / 2, y + (h - 8) / 2, !active ? 0xFF6D6888 : on ? INK : TEXT, false);
        }
    }

    /** "Speed  ‹ 1.0x ›": click the right half for the next one, the left half for the one before, or scroll over it */
    public static final class Pick extends Button {
        final String label;
        final Supplier<String> value;
        final IntConsumer step;
        public Pick(int x, int y, int w, String label, Supplier<String> value, IntConsumer step) { super(x, y, w, 16, Component.literal(label), b -> {}, DEFAULT_NARRATION); this.label = label; this.value = value; this.step = step; }
        public Pick tip(String s) { setTooltip(Tooltip.create(Component.literal(s))); return this; }
        public Pick enabled(boolean b) { active = b; return this; }
        private int split() { return Math.max(50, width * 2 / 5); }
        @Override public void onClick(double mx, double my) { step.accept(mx < getX() + split() + (width - split()) / 2.0 ? -1 : 1); }
        @Override public void onPress() { step.accept(1); }
        @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) { if (!active || !isMouseOver(mx, my) || dy == 0) return false; step.accept(dy > 0 ? 1 : -1); return true; }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float p) {
            Font f = Minecraft.getInstance().font;
            int x = getX() + split(), y = getY(), w = width - split();
            g.drawString(f, fit(label, split() - 4), getX(), y + 4, active ? SOFT : 0xFF6D6888, false);
            boolean hot = isHoveredOrFocused() && active;
            g.fill(x, y, x + w, y + 16, hot ? 0xFF000000 | Highway.CYAN : LINE);
            g.fill(x + 1, y + 1, x + w - 1, y + 15, 0xFF211D38);
            if (active) { g.drawString(f, "<", x + 5, y + 4, SOFT, false); g.drawString(f, ">", x + w - 10, y + 4, SOFT, false); }
            String s = fit(value.get(), w - 28);
            g.drawString(f, s, x + (w - f.width(s)) / 2, y + 4, active ? TEXT : SOFT, false);
        }
    }

    public static int wrap(int i, int n) { return n <= 0 ? 0 : ((i % n) + n) % n; }
    private Ui() {}
}
