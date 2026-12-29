package dev.rhythmmod.client;

import dev.rhythmmod.Msg;
import dev.rhythmmod.RhythmMod;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The group getting ready: who's on which side, who plays what. */
public class LobbyScreen extends Screen {
    private int right, rightW;
    public LobbyScreen() { super(Component.literal("Group")); }
    void refresh() { if (minecraft != null) rebuildWidgets(); }

    private static CompoundTag l() { return Session.lobby == null ? new CompoundTag() : Session.lobby; }
    private static boolean battle() { return l().getString("mode").equals("battle"); }
    private static List<CompoundTag> parts() { List<CompoundTag> o = new ArrayList<>(); for (Tag t : l().getCompound("song").getCompound("diffs").getCompound(l().getString("diff")).getList("parts", Tag.TAG_COMPOUND)) o.add((CompoundTag) t); return o; }
    private static String partName(String id) { for (CompoundTag p : parts()) if (p.getString("id").equals(id)) return p.getString("name"); return "-"; }
    private static String side(int s) { return s == 2 ? "Audience" : !battle() ? "Band" : s == 0 ? "Side A" : "Side B"; }

    @Override protected void init() {
        right = width / 2 + 6;
        rightW = width - right - 10;
        boolean host = Session.host();
        CompoundTag me = Session.mine();
        int y = 62;
        List<String> diffs = new ArrayList<>(l().getCompound("song").getCompound("diffs").getAllKeys());
        // NBT forgets the order; the song knows it if it's here
        Library.Entry e = Library.get(l().getString("hash"));
        if (e != null) diffs = List.copyOf(e.song().charts.keySet());
        List<String> ds = diffs;
        addRenderableWidget(new Ui.Pick(right, y, rightW, "Difficulty", () -> l().getString("diff"), d -> { if (!ds.isEmpty()) Session.send(Msg.of("set").with("diff", ds.get(Ui.wrap(ds.indexOf(l().getString("diff")) + d, ds.size())))); }).enabled(host)); y += 18;
        addRenderableWidget(new Ui.Pick(right, y, rightW, "Mode", () -> battle() ? "Battle" : "Band", d -> Session.send(Msg.of("set").with("mode", battle() ? "team" : "battle"))).enabled(host)); y += 18;
        if (battle()) { addRenderableWidget(new Ui.Pick(right, y, rightW, "Rules", () -> l().getBoolean("turns") ? "Take turns" : "All at once", d -> Session.send(Msg.of("set").with("turns", !l().getBoolean("turns")))).enabled(host).tip("Taking turns: each side plays four bars, then the other. Songs with their own player and opponent parts already do this.")); y += 18; }
        addRenderableWidget(new Ui.Pick(right, y, rightW, "Song speed", () -> String.format(Locale.ROOT, "%.2fx", l().getDouble("rate")), d -> Session.send(Msg.of("set").with("rate", Math.round((l().getDouble("rate") + d * .05) * 20) / 20.0))).enabled(host)); y += 24;
        addRenderableWidget(new Ui.Pick(right, y, rightW, "You're in", () -> side(Session.mine().getInt("side")), d -> { int[] o = battle() ? new int[]{0, 1, 2} : new int[]{0, 2}; int i = 0; for (int k = 0; k < o.length; k++) if (o[k] == Session.mine().getInt("side")) i = k; Session.send(Msg.of("me").with("side", o[Ui.wrap(i + d, o.length)])); })); y += 18;
        if (me.getInt("side") != 2) {
            addRenderableWidget(new Ui.Pick(right, y, rightW, "Your part", () -> partName(Session.mine().getString("part")), d -> { List<CompoundTag> p = parts(); if (p.isEmpty()) return; int i = 0; for (int k = 0; k < p.size(); k++) if (p.get(k).getString("id").equals(Session.mine().getString("part"))) i = k; Session.send(Msg.of("me").with("part", p.get(Ui.wrap(i + d, p.size())).getString("id"))); })); y += 20;
            addRenderableWidget(new InstrumentPicker(right, y, rightW, height - 50 - y, () -> Session.mine().getString("instrument"), i -> { Config.now.instrument = i; Config.save(); Session.send(Msg.of("me").with("instrument", i).with("poses", PoseSet.of(i).tag())); }));
        }
        int by = height - 28, w = (width - 28) / 4;
        if (host) {
            addRenderableWidget(new Ui.Flat(10, by, w, 20, "Change song", () -> minecraft.setScreen(new SongScreen(null, true))));
            addRenderableWidget(new Ui.Flat(18 + w * 2, by, w * 2, 20, "Start the show", () -> Session.send(Msg.of("start"))).accent(Highway.PINK).on(true));
        } else if (me.getInt("side") != 2) {
            boolean r = me.getBoolean("ready");
            addRenderableWidget(new Ui.Flat(18 + w * 2, by, w * 2, 20, r ? "Ready! (click to wait)" : "I'm ready", () -> Session.send(Msg.of("me").with("ready", !r))).accent(r ? Highway.LIME : Highway.PINK).on(true).enabled(me.getBoolean("have")));
        }
        addRenderableWidget(new Ui.Flat(14 + w, by, w, 20, "Leave", () -> { Session.leave(); minecraft.setScreen(null); }).accent(Highway.RED));
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() { if (Session.lobby == null) minecraft.setScreen(null); }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        CompoundTag song = l().getCompound("song");
        g.pose().pushPose();
        g.pose().translate(10, 12, 0);
        g.pose().scale(1.6f, 1.6f, 1);
        g.drawString(font, Ui.fit(song.getString("title").isEmpty() ? "No song yet" : song.getString("title"), (int) ((width - 20) / 1.6)), 0, 0, Ui.TEXT, true);
        g.pose().popPose();
        g.drawString(font, song.getString("artist"), 10, 30, Ui.SOFT, false);
        int y = 46, w = width / 2 - 16;
        for (int s = 0; s < 3; s++) {
            if (s == 1 && !battle()) continue;
            int c = s == 0 ? Highway.LIME : s == 1 ? Highway.RED : Highway.CYAN;
            g.drawString(font, side(s), 10, y, 0xFF000000 | c, false);
            g.fill(14 + font.width(side(s)), y + 4, 10 + w, y + 5, 0x60000000 | c);
            y += 12;
            boolean any = false;
            for (CompoundTag m : Session.members()) {
                if (m.getInt("side") != s) continue;
                any = true;
                Ui.panel(g, 10, y, w, 18);
                if (s != 2 && RhythmMod.INSTRUMENTS.containsKey(m.getString("instrument"))) g.renderItem(new ItemStack(RhythmMod.INSTRUMENTS.get(m.getString("instrument"))), 12, y + 1);
                boolean boss = m.getUUID("id").equals(l().getUUID("host")), mine = minecraft.player != null && m.getUUID("id").equals(minecraft.player.getUUID());
                String state = !m.getBoolean("have") ? (mine && Session.download >= 0 ? "getting the song " + (int) (Session.download * 100) + "%" : "getting the song") : boss ? "host" : m.getBoolean("ready") ? "ready" : s == 2 ? "" : "not ready";
                g.drawString(font, state, 6 + w - font.width(state), y + 5, m.getBoolean("ready") || boss ? 0xFF000000 | Highway.LIME : Ui.SOFT, false);
                g.drawString(font, Ui.fit(m.getString("name") + (s == 2 ? "" : "  " + partName(m.getString("part"))), w - 34 - font.width(state)), 32, y + 5, Ui.TEXT, false);
                y += 20;
            }
            if (!any) { g.drawString(font, s == 1 ? "Nobody yet: the Rhythm Bot will play" : s == 2 ? "Nobody watching" : "Nobody yet", 14, y + 1, 0xFF7F79A3, false); y += 12; }
            y += 5;
        }
        g.drawString(font, "Others join with /rhythm join " + l().getInt("id") + " or the message in chat", 10, height - 40, 0xFF7F79A3, false);
    }
}
