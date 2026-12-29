package dev.rhythmmod.client;

import com.mojang.realmsclient.RealmsMainScreen;
import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;

/** The main menu: you in front, and the band behind you playing the song you hear. It's still a TitleScreen, so mods that look for one find it. */
public class EncoreTitle extends TitleScreen {
    /** somebody asked for the game's own menu, until they ask for this one again */
    static boolean normal;
    public static boolean wanted(Minecraft mc, Screen s) { return Config.now.title && !normal && (s == null ? mc.level == null : s.getClass() == TitleScreen.class); }

    private static final int YOU = 3;
    private static final String[] WHO = {"Moth", "Nova", "Echo", null, "Rhythm Bot", "Juno", "Virus"}, PLAYS = {"violin", "saxophone", "bass_guitar", "", "keytar", "trombone", "launchpad"}, PART = {"violin", "saxophone", "bass", "player", "keytar", "trombone", "launchpad"};
    private static final int[] COLOR = {Highway.PINK, Highway.CYAN, Highway.LIME, Highway.RED, Highway.GOLD, 0xA98BFF, 0xD8D8E8};
    /** where they stand, from 0 to 1 */
    private static final double[] AT = {.082, .206, .334, .5, .668, .79, .9};
    private static final String[] LETTERS = {"11111 10000 10000 11110 10000 10000 11111", "10001 11001 11001 10101 10011 10011 10001", "01111 10000 10000 10000 10000 10000 01111", "01110 10001 10001 10001 10001 10001 01110", "11110 10001 10001 11110 10100 10010 10001", "11111 10000 10000 11110 10000 10000 11111"};

    /** One of the seven at the bottom. */
    private final class Tab extends AbstractButton {
        final int i; final String what; final Runnable go;
        Tab(int i, int x, int y, int w, int h, String name, String what, Runnable go) { super(x, y, w, h, Component.literal(name)); this.i = i; this.what = what; this.go = go; }
        @Override public void onPress() { go.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput o) { defaultButtonNarrationText(o); }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float p) {
            double k = lit[i];
            int c = COLOR[i];
            g.fill(getX(), getY(), getX() + width, getY() + height, 0xFF1D182E);
            g.fill(getX(), getY(), getX() + width, getY() + height, (int) (255 * k) << 24 | c);
            g.fill(getX(), getY(), getX() + width, getY() + 4, 0xFF000000 | c);
            var f = Minecraft.getInstance().font;
            float s = Math.min(1, (width - 6f) / f.width(getMessage()));
            g.pose().pushPose();
            g.pose().translate(getX() + width / 2f - f.width(getMessage()) * s / 2, getY() + 4 + (height - 4) / 2f - 4 * s, 0);
            g.pose().scale(s, s, 1);
            g.drawString(f, getMessage(), 0, 0, !active ? 0xFF6F6A88 : k > .5 ? 0xFF120E1C : 0xFFE4DEFA, false);
            g.pose().popPose();
        }
    }
    /** Small ones in the corner. */
    private final class Word extends AbstractButton {
        final Runnable go;
        Word(int x, int y, String name, Runnable go) { super(x, y, Minecraft.getInstance().font.width(name) + 4, 11, Component.literal(name)); this.go = go; }
        @Override public void onPress() { go.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput o) { defaultButtonNarrationText(o); }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float p) { g.drawString(Minecraft.getInstance().font, getMessage(), getX() + 2, getY() + 2, isHoveredOrFocused() ? 0xFFFFFFFF : 0xFF8F88B5, false); }
    }

    private final Tab[] tabs = new Tab[7];
    private final double[] lit = new double[7];
    private final Figure[] band = new Figure[7];
    private final int[] next = new int[7];
    private final double[][] held = new double[7][9];
    private double was = -1;
    private int on = YOU;
    private long born = System.nanoTime();

    public EncoreTitle() { super(false); normal = false; }

    @Override protected void init() {
        int h = Math.max(24, Math.min(34, height / 11)), gap = 3, w = (width - 12 - gap * 6) / 7, y = height - h - 3;
        Object[][] t = {
            {"Weeks", "Songs in a row, against somebody. One score for all of them", (Runnable) () -> Stagehand.go(this, () -> new WeekScreen(null))},
            {"Freeplay", "Any song, any way you like: every style, twist and instrument", (Runnable) () -> Stagehand.go(this, () -> new SongScreen(null, false))},
            {"Multiplayer", minecraft.allowsMultiplayer() ? "Servers and friends" : "Multiplayer is turned off for this account", (Runnable) () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this))},
            {"Singleplayer", "Your worlds", (Runnable) () -> minecraft.setScreen(new SelectWorldScreen(this))},
            {"Mods", "Everything else you have installed", (Runnable) () -> minecraft.setScreen(ModsScreen.of(this))},
            {"Options", "Video, sound, controls", (Runnable) () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options))},
            {"Quit game", "Virus: wait. one more song", (Runnable) minecraft::stop}};
        for (int i = 0; i < 7; i++) tabs[i] = addRenderableWidget(new Tab(i, 6 + i * (w + gap), y, i == 6 ? width - 6 - (6 + 6 * (w + gap)) : w, h, (String) t[i][0], (String) t[i][1], (Runnable) t[i][2]));
        tabs[2].active = minecraft.allowsMultiplayer();
        int k = 4;
        Object[][] words = {{"Encore settings", (Runnable) () -> minecraft.setScreen(new SettingsScreen(this))}, {"Realms", (Runnable) () -> minecraft.setScreen(new RealmsMainScreen(this))}, {"Language", (Runnable) () -> minecraft.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager()))}, {"Accessibility", (Runnable) () -> minecraft.setScreen(new AccessibilityOptionsScreen(this, minecraft.options))}, {"Normal menu", (Runnable) () -> { normal = true; minecraft.setScreen(new TitleScreen()); }}};
        for (Object[] q : words) { Word b = addRenderableWidget(new Word(4, k, (String) q[0], (Runnable) q[1])); if (q[0].equals("Normal menu")) b.setTooltip(Tooltip.create(Component.literal("The game's own menu, with the buttons other mods put there"))); k += 11; }
        if (band[0] == null) {
            double bpm = Theme.song() == null ? 120 : Theme.song().bpmAt(0);
            for (int i = 0; i < 7; i++) band[i] = new Figure(WHO[i], i == YOU ? Config.now.instrument : PLAYS[i], bpm);
            was = -1;
        }
    }
    @Override public void removed() { super.removed(); for (int i = 0; i < 7; i++) if (band[i] != null) { band[i].close(); band[i] = null; } }
    @Override public void tick() { Theme.start(); Library.check(); }

    /** Everybody plays what's in their part. */
    private void play(double t) {
        Chart c = Theme.chart();
        if (c == null || t < 0) return;
        boolean jumped = was < 0 || t < was || t > was + 1500;
        for (int i = 0; i < 7; i++) {
            Part p = c.parts.get(PART[i]);
            if (p == null) continue;
            if (jumped) { next[i] = 0; while (next[i] < p.notes.size() && p.notes.get(next[i]).time() < t) next[i]++; }
            for (; next[i] < p.notes.size() && p.notes.get(next[i]).time() <= t; next[i]++) { Note n = p.notes.get(next[i]); band[i].hit(n.lane(), n.length() > 120); held[i][n.lane()] = n.length() > 120 ? n.end() : 0; }
            for (int l = 0; l < 9; l++) if (held[i][l] > 0 && (jumped || t > held[i][l])) { held[i][l] = 0; band[i].letGo(l); }
        }
        was = t;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        double t = Theme.time(), beat = t >= 0 && Theme.song() != null ? Theme.song().beatAt(t) : (System.nanoTime() - born) / 5e8, pulse = Math.exp(-(beat - Math.floor(beat)) * 4);
        play(t);
        int pick = -1;
        for (int i = 0; i < 7; i++) if (tabs[i].isHovered()) pick = i;
        if (pick < 0) for (int i = 0; i < 7; i++) if (tabs[i].isFocused()) pick = i;
        on = pick < 0 ? YOU : pick;
        for (int i = 0; i < 7; i++) lit[i] += ((i == on ? 1 : 0) - lit[i]) * .2;
        int bar = tabs[0].getY();
        double floor = bar - 14, back = floor - height * .17, front = floor - height * .035;
        g.fill(0, 0, width, height, 0xFF0F0C1A);
        var pen = Styles.pen(g);
        // the dance floor, getting narrower to the back
        int cols = 16;
        for (int r = 0; r < 4; r++) for (int i = 0; i < cols; i++) {
            double y0 = back + (floor - back) * Math.pow(r / 4.0, 1.25), y1 = back + (floor - back) * Math.pow((r + 1) / 4.0, 1.25), k0 = .8 + .22 * (y0 - back) / (floor - back), k1 = .8 + .22 * (y1 - back) / (floor - back);
            double a = (i - cols / 2.0) / cols, b = a + 1.0 / cols, in = .0025;
            boolean flash = Math.floorMod(i * 7 + r * 5 + (int) Math.floor(beat), 5) == 0;
            int c = Highway.tint((i + r) % 2 == 0 ? Highway.CYAN : Highway.PINK, (float) (flash ? .42 + .4 * pulse : .36));
            pen.quad(width * (.5 + (a + in) * k0), y0 + 1, width * (.5 + (b - in) * k0), y0 + 1, width * (.5 + (b - in) * k1), y1 - 1, width * (.5 + (a + in) * k1), y1 - 1, 0xFF000000 | c);
        }
        g.flush();
        // lights from above
        Glow.begin(g);
        for (int i = 0; i < 7; i++) {
            double x = width * AT[i], a = i == YOU ? .34 + .1 * pulse : .05 + (.4 + .1 * pulse) * lit[i], sway = Math.sin(beat * Math.PI / 8 + i) * width * .006, wide = width * (i == YOU ? .1 : .068);
            Glow.quad(x + sway - 4, -4, a, x + sway + 4, -4, a, x + wide, floor, 0, x - wide, floor, 0, COLOR[i]);
            Glow.spot(x, i == YOU ? front : back + height * .05, wide * .9, height * .035, COLOR[i], a * 1.3);
        }
        Glow.end();
        logo(g, pulse);
        // the band, and you
        double size = Math.min(height * .2, width * .115);
        for (int i = 0; i < 7; i++) if (i != YOU) band[i].draw(g, width * AT[i], back + height * .055 + 5 * lit[i], 70, size * (1 + .13 * lit[i]), (YOU - i) * -7, .42 + .58 * lit[i], beat);
        band[YOU].draw(g, width * AT[YOU], front, 190, Math.min(height * .275, width * .17), 0, 1, beat);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        String name = minecraft.getUser().getName();
        int nw = font.width(name), ny = (int) (front - Math.min(height * .275, width * .17) * 2.02) - 8;
        int cell = Math.max(3, Math.min(width / 2 / 35, height / 40));
        ny = Math.max(ny, Math.max(6, height / 28) + 7 * cell + cell / 2 + 4); // never over the logo
        g.fill(width / 2 - nw / 2 - 3, ny - 2, width / 2 + nw / 2 + 3, ny + 10, 0xA0000000);
        g.drawCenteredString(font, name, width / 2, ny, 0xFFFFFFFF);
        g.fill(0, (int) floor, width, height, 0xFF0B0914);
        g.drawCenteredString(font, tabs[on].what, width / 2, (int) floor + 3, 0xFFF1ECFF);
        String v = "Minecraft " + SharedConstants.getCurrentVersion().getName(), own = "Copyright Mojang AB. Do not distribute!";
        if (width > font.width(tabs[on].what) + 2 * font.width(own) + 20) { g.drawString(font, v, 6, (int) floor + 3, 0xFF6F6A88, false); g.drawString(font, own, width - 6 - font.width(own), (int) floor + 3, 0xFF6F6A88, false); }
        for (var c : children()) if (c instanceof net.minecraft.client.gui.components.Renderable r) r.render(g, mx, my, partial);
        g.pose().popPose();
    }

    /** ENCORE in blocks, a letter a colour, bouncing one after the other. */
    private void logo(GuiGraphics g, double pulse) {
        int c = Math.max(3, Math.min(width / 2 / 35, height / 40)), x0 = (width - 35 * c) / 2, y0 = Math.max(6, height / 28);
        int[] color = {Highway.PINK, Highway.CYAN, Highway.LIME, Highway.RED, Highway.GOLD, 0xA98BFF};
        double t = Theme.time(), beat = Theme.song() == null || t < 0 ? 0 : Theme.song().beatAt(t);
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < 6; i++) {
            String[] rows = LETTERS[i].split(" ");
            int up = Math.floorMod((int) Math.floor(beat), 6) == i ? (int) Math.round(c * .7 * pulse) : 0;
            for (int y = 0; y < 7; y++) for (int x = 0; x < 5; x++) if (rows[y].charAt(x) == '1') {
                int px = x0 + (i * 6 + x) * c, py = y0 + y * c - up;
                if (pass == 0) g.fill(px, py, px + c + c / 2, py + c + c / 2, 0xFF4A1A4A);
                else g.fill(px, py, px + c, py + c, 0xFF000000 | (y == 0 ? 0xFFFFFF : color[i]));
            }
        }
        String e = "E D I T I O N";
        g.pose().pushPose();
        float s = Math.max(1, c / 5f);
        g.pose().translate(x0 + 36 * c, y0 + 7 * c - 8 * s, 0);
        g.pose().scale(s, s, 1);
        if (x0 + 36 * c + font.width(e) * s < width - 2) g.drawString(font, e, 0, 0, 0xFFFFFFFF, true);
        g.pose().popPose();
    }
}
