package dev.rhythmmod.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** The first menu: weeks, freeplay, and everything else. */
public class HomeScreen extends Screen implements Pad.Spots {
    private record Way(String name, String what, int color, Runnable go) {}
    private static int on;
    private final BlockPos stage;
    private final List<Way> ways = new ArrayList<>();
    private final double[] grown = new double[8];
    private double mouseX = -1, mouseY = -1;

    HomeScreen(BlockPos stage) { super(Component.literal("Encore Edition")); this.stage = stage; Library.check(); }

    @Override protected void init() {
        ways.clear();
        ways.add(new Way("Weeks", "Songs in a row, against somebody. One score for all of them", Highway.PINK, () -> minecraft.setScreen(new WeekScreen(this))));
        ways.add(new Way("Freeplay", "Any song, any way you like: every style, twist and instrument", Highway.CYAN, () -> minecraft.setScreen(new SongScreen(stage, false))));
        ways.add(new Way("Find songs", "Search eleven sites and get songs without leaving the game", Highway.LIME, () -> minecraft.setScreen(new BrowseScreen(this))));
        ways.add(new Way("Play together", Session.canTalk() ? "Join a battle or a band on this server. To start one, go to Freeplay" : "This server doesn't have the mod, so you can only play alone", Highway.RED, () -> { if (Session.canTalk()) minecraft.setScreen(new GroupsScreen(this)); }));
        ways.add(new Way("Poses", "How you look while you play, and your own animations", Highway.GOLD, () -> minecraft.setScreen(new PoseScreen(this))));
        ways.add(new Way("Settings", "Keys, controllers, speed, looks and sound", 0xA98BFF, () -> minecraft.setScreen(new SettingsScreen(this))));
        ways.add(new Way("Help", "The tutorial, and how everything works", 0xD8D8E8, () -> minecraft.setScreen(new GuideScreen(this, 0))));
        on = Math.min(on, ways.size() - 1);
    }
    @Override public void tick() { if (!Config.now.met) { Config.now.met = true; Config.save(); minecraft.setScreen(new GuideScreen(this, 0)); } }
    private int top() { return Math.max(46, height / 5); }
    private int row() { return Math.min(34, (height - top() - 24) / ways.size()); }
    @Override public List<int[]> spots() { List<int[]> l = new ArrayList<>(); for (int i = 0; i < ways.size(); i++) l.add(new int[]{16, top() + i * row(), width / 2 - 20, row()}); return l; }
    private int at(double mx, double my) { int i = (int) Math.floor((my - top()) / row()); return mx < 8 || mx > width * .45 || i < 0 || i >= ways.size() ? -1 : i; }

    private void go() { minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.2f)); ways.get(on).go.run(); }
    @Override public boolean mouseClicked(double mx, double my, int b) { int i = at(mx, my); if (i < 0) return super.mouseClicked(mx, my, b); on = i; go(); return true; }
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) { on = Ui.wrap(on - (int) Math.signum(dy), ways.size()); return true; }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        switch (key) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> { on = Ui.wrap(on - 1, ways.size()); return true; }
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> { on = Ui.wrap(on + 1, ways.size()); return true; }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> { go(); return true; }
            default -> { return super.keyPressed(key, scan, mods); }
        }
    }
    @Override public void onClose() { if (Stagehand.here) Stagehand.leave(); else super.onClose(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onFilesDrop(List<java.nio.file.Path> files) { Library.add(files); minecraft.setScreen(new SongScreen(stage, false)); }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        if (mx != mouseX || my != mouseY) { boolean moved = mouseX >= 0; mouseX = mx; mouseY = my; int i = at(mx, my); if (moved && i >= 0) on = i; } // only once the mouse really moves
        Ui.back(g, width, height);
        double t = System.nanoTime() / 1e9, beat = Math.exp(-(t * 2 % 1) * 4);
        Way w = ways.get(on);
        // arrows drifting up on the right, in the colour of what's picked
        Glow.begin(g);
        Glow.spot(width * .78, height * .5, height * (.55 + .03 * beat), w.color, .2);
        Glow.end();
        Styles pen = Styles.pen(g);
        for (int i = 0; i < 16; i++) {
            double x = width * (.6 + .38 * ((i * .618) % 1)), f = ((t * (.045 + i % 5 * .012) + i * .37) % 1), y = height * (1.08 - 1.16 * f), r = 8 + i % 4 * 5;
            pen.sign(x, y, r, i % 4, (int) (46 * Math.sin(f * Math.PI)) << 24 | Highway.color(i % 4, 4));
        }
        Overdrive.big(g, "ENCORE EDITION", 16 + font.width("ENCORE EDITION") * 1.2, top() - 24, 2.4 + .05 * beat, 0xFFFFFFFF, 0x4A1A4A);
        for (int i = 0; i < ways.size(); i++) {
            Way q = ways.get(i);
            grown[i] += ((i == on ? 1 : 0) - grown[i]) * .22;
            double k = grown[i], y = top() + i * row() + row() / 2.0;
            if (k > .02) pen.quad(8, y - row() * .45, (int) (150 * k) << 24 | q.color, 12 + width * .42 * k, y - row() * .45, q.color & 0xFFFFFF, 12 + width * .38 * k, y + row() * .45, q.color & 0xFFFFFF, 8, y + row() * .45, (int) (150 * k) << 24 | q.color);
            g.flush();
            g.fill(8, (int) (y - row() * .45), 11, (int) (y + row() * .45), 0xFF000000 | q.color);
            double s = 1.35 + .55 * k;
            g.pose().pushPose();
            g.pose().translate(20 + 10 * k, y - 4 * s, 0);
            g.pose().scale((float) s, (float) s, 1);
            g.drawString(font, q.name, 0, 0, i == on ? 0xFFFFFFFF : 0xFFB5B0D4, true);
            g.pose().popPose();
        }
        int x = (int) (width * .58), y = height - 44;
        for (var l : font.split(Component.literal(w.what), width - x - 12)) { g.drawString(font, l, x, y, Ui.TEXT, true); y += 11; }
        String v = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("rhythmmod").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
        g.drawString(font, v, width - 6 - font.width(v), 8, 0xFF5F5A80, false);
    }
}
