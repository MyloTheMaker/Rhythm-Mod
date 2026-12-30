package dev.rhythmmod.client;

import dev.rhythmmod.client.devices.Wii;
import dev.rhythmmod.wii.Remote;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Connect a Wii Remote without the PIN window, and see that it works. */
public class WiiScreen extends Screen {
    private final Screen from;
    private boolean busy;
    private int count = -1;
    WiiScreen(Screen from) { super(Component.literal("Wii Remotes")); this.from = from; Wii.start(); }

    @Override protected void init() {
        busy = Wii.connecting;
        count = Wii.ALL.size();
        int w = 150, x = width / 2 - w - 3, y = height - 94;
        boolean can = Wii.WINDOWS || Wii.LINUX;
        if (busy) addRenderableWidget(new Ui.Flat(x, y, w, 20, "Stop looking", Wii::cancel).accent(Highway.RED));
        else addRenderableWidget(new Ui.Flat(x, y, w, 20, Wii.there() ? "Connect another" : "Connect", Wii::connect).accent(Highway.LIME).on(!Wii.there()).enabled(can));
        addRenderableWidget(new Ui.Flat(x + w + 6, y, w, 20, "Forget them all", Wii::forget).accent(Highway.RED).enabled(Wii.WINDOWS && !busy).tip("Makes Windows forget every Wii Remote. Helps when one was paired before and doesn't connect any more."));
        addRenderableWidget(new Ui.Pick(x, y + 24, w, "Held", () -> "upright".equals(Config.now.wiiHold) ? "Upright" : "Sideways", d -> Config.now.wiiHold = "upright".equals(Config.now.wiiHold) ? "sideways" : "upright").tip("How you hold a remote with nothing plugged in. Sideways: the D-pad is on the left, 1 and 2 on the right."));
        addRenderableWidget(new Ui.Pick(x + w + 6, y + 24, w, "Shake it", () -> Config.now.wiiShake ? "Overdrive" : "Nothing", d -> Config.now.wiiShake = !Config.now.wiiShake).tip("Two quick shakes start Overdrive. You can also make a swing a lane, in Keys."));
        addRenderableWidget(new Ui.Pick(x + 40, y + 44, w * 2 + 6 - 80, "Songs get", () -> Config.now.wiiTwo ? "Two buttons" : "All their lanes", d -> Config.now.wiiTwo = !Config.now.wiiTwo).tip("Two buttons: with nothing plugged into the remote, every song is changed so that 1 and 2 are all you need (A and B when you hold it upright). Only when you play alone."));
        addRenderableWidget(new Ui.Flat(width / 2 - 104, height - 24, 100, 18, "Buttons...", () -> minecraft.setScreen(new KeysScreen(from instanceof KeysScreen k ? k.from() : from, 2))));
        addRenderableWidget(new Ui.Flat(width / 2 + 4, height - 24, 100, 18, "Done", this::onClose).accent(Highway.PINK).on(true));
    }
    @Override public void tick() { if (busy != Wii.connecting || count != Wii.ALL.size()) rebuildWidgets(); }
    @Override public void removed() { if (Wii.connecting) Wii.cancel(); }
    @Override public void onClose() { Config.save(); minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawCenteredString(font, "Wii Remotes", width / 2, 14, Ui.TEXT);
        int y = 32, w = Math.min(330, width - 90);
        String how = Wii.WINDOWS || Wii.LINUX ? "1. Take the battery cover off the back of the remote.\n2. Press Connect here.\n3. Press the small red SYNC button next to the batteries. The four lights blink.\n\nNo PIN needed, the mod does that part. After that, any button on the remote connects it again."
            : "Macs can't pair Wii Remotes any more, so the mod can't connect one here.";
        int x = width / 2 - w / 2 + 34;
        for (var l : font.split(Component.literal(how), w - 34)) { g.drawString(font, l, x, y, Ui.SOFT, false); y += 10; }
        back(g, x - 34, 34);
        y += 6;
        String s = Wii.denied ? "There is a remote, but Linux doesn't let programs read it. Add a udev rule for hidraw with vendor 057e" : Wii.said;
        if (!s.isEmpty()) for (var l : font.split(Component.literal(s), w)) { g.drawCenteredString(font, l, width / 2, y, 0xFF000000 | (s.startsWith("Connected") ? Highway.LIME : Wii.connecting ? Highway.CYAN : Highway.GOLD)); y += 10; }
        y += 4;
        for (Remote r : Wii.ALL) {
            if (y > height - 116) break;
            Remote.Way way = r.way(Config.now.wiiHold);
            StringBuilder b = new StringBuilder();
            for (int c : r.down()) b.append(b.isEmpty() ? "" : ", ").append(Remote.name(c));
            String line = (r.slot + 1) + ".  " + (r.ext == Remote.Ext.PRO ? "Wii U Pro Controller" : r.ext == Remote.Ext.WAITING ? "Wii Remote, something was plugged in..." : r.ext == Remote.Ext.UNKNOWN ? "Wii Remote, with something the mod doesn't know" : "Wii Remote, " + way.title.toLowerCase()) + (r.battery >= 0 ? ", battery " + r.battery + "%" : "");
            g.fill(width / 2 - w / 2, y - 2, width / 2 + w / 2, y + 21, Ui.LINE);
            g.fill(width / 2 - w / 2 + 1, y - 1, width / 2 + w / 2 - 1, y + 20, 0xFF1B1830);
            g.drawString(font, line, width / 2 - w / 2 + 6, y + 1, Ui.TEXT, false);
            g.drawString(font, b.isEmpty() ? "Press something" : Ui.fit(b.toString(), w - 12), width / 2 - w / 2 + 6, y + 11, b.isEmpty() ? 0xFF7F79A3 : 0xFF000000 | Highway.CYAN, false);
            y += 26;
        }
    }
    /** The back of a remote without its cover, with the button to press. */
    private void back(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 22, y + 74, 0xFFE8E8EE);
        g.fill(x + 1, y + 1, x + 21, y + 73, 0xFFD2D2DC);
        g.fill(x + 3, y + 22, x + 19, y + 71, 0xFF6A6A78);
        for (int i = 0; i < 2; i++) { g.fill(x + 4 + i * 8, y + 25, x + 10 + i * 8, y + 58, 0xFF2E2E3A); g.fill(x + 4 + i * 8, y + 25, x + 10 + i * 8, y + 34, 0xFFC98A3A); }
        boolean on = System.currentTimeMillis() / 350 % 2 == 0;
        if (on) g.fill(x + 7, y + 61, x + 15, y + 69, 0x80FF4A4A);
        g.fill(x + 9, y + 63, x + 13, y + 67, 0xFFE0202A);
    }
}
