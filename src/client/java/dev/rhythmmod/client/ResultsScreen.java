package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class ResultsScreen extends Screen {
    private final CompoundTag r;
    private final double late;
    private final boolean solo = Session.solo;
    private CameraType view;
    private boolean again, set, hidden, kept, best;
    private final boolean story = Week.story;

    ResultsScreen(CompoundTag r, Session.Player me) { super(Component.literal("Results")); this.r = r; late = me == null || me.run.offCount < 20 ? 0 : me.run.offBy / me.run.offCount / Session.rate; }

    @Override protected void init() {
        if (view == null) { view = minecraft.options.getCameraType(); hidden = minecraft.options.hideGui; if (!StageCamera.Vr.on()) minecraft.options.hideGui = true; if (Config.now.camera && !StageCamera.Vr.on()) minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
        int y = height - 28;
        if (solo && Session.me != null) Week.count(Session.me.run.score, Session.me.run.accuracy());
        if (!kept && solo && Session.me != null && !Session.helped && !Session.failed && Session.rate >= 1 && Session.song != null) { kept = true; best = Scores.add(Scores.song(Session.song.id, Session.diff, Session.me.part.id), Session.me.run.score, Session.me.run.accuracy(), Session.me.run.counts[4]); }
        Library.Entry next = solo && Session.me != null ? Week.next() : null;
        if (next != null) {
            addRenderableWidget(new Ui.Flat(width / 2 - 158, y, 100, 20, "Again", this::retry).accent(Highway.LIME));
            addRenderableWidget(new Ui.Flat(width / 2 - 54, y, 108, 20, "Next: " + next.song().title, () -> { again = true; Week.advance(); }).accent(Highway.PINK).on(true));
            addRenderableWidget(new Ui.Flat(width / 2 + 58, y, 100, 20, "Stop here", this::onClose));
        } else if (solo && Session.me != null) addRenderableWidget(new Ui.Flat(width / 2 - 104, y, 100, 20, "Again", this::retry).accent(Highway.LIME));
        if (next == null) addRenderableWidget(new Ui.Flat(solo ? width / 2 + 4 : width / 2 - 50, y, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
        if (Math.abs(late) > 12 && !set) addRenderableWidget(new Ui.Flat(width / 2 - 120, y - 22, 240, 16, "You were " + Math.round(Math.abs(late)) + " ms " + (late > 0 ? "late" : "early") + " on average. Fix the delay", () -> { Config.now.delay = Math.max(-200, Math.min(500, Math.round(Config.now.delay + late))); Config.save(); set = true; rebuildWidgets(); }));
    }
    private void retry() {
        Session.Player me = Session.me;
        Library.Entry e = Session.song == null ? null : Library.get(Session.song.id);
        if (me == null || e == null) { onClose(); return; }
        String d = Session.diff, part = me.part.id;
        String inst = me.instrument;
        double rate = Session.rate;
        again = true;
        Week.uncount(me.run.score, me.run.accuracy());
        Session.playSolo(e, d, part, inst, rate, false, null);
    }
    @Override public void removed() { if (view != null) { minecraft.options.setCameraType(view); minecraft.options.hideGui = hidden; } if (!again) { Session.stop(); Week.stop(); } }
    @Override public void onClose() { minecraft.setScreen(!solo && Session.lobby != null ? new LobbyScreen() : story ? new WeekScreen(null) : Stagehand.back()); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        ListTag l = r.getList("list", Tag.TAG_COMPOUND);
        int win = r.getInt("winner");
        CompoundTag me = l.isEmpty() ? new CompoundTag() : l.getCompound(0);
        for (Tag t : l) if (minecraft.player != null && ((CompoundTag) t).getUUID("id").equals(minecraft.player.getUUID())) me = (CompoundTag) t;
        String head = win == 2 ? "It's a tie!" : win >= 0 ? (win == me.getInt("side") ? "You win!" : "Side " + (win == 0 ? "A" : "B") + " wins!") : me.getBoolean("failed") ? "So close!" : me.getInt("miss") == 0 ? "Full combo!" : "Song complete!";
        if (solo && Session.helped) head = "Botplay did that one";
        if (story && Week.on() && Week.next() == null && !me.getBoolean("failed")) head = Week.record ? "Week complete! New record" : "Week complete!";
        else if (best && solo && !Session.helped) head += "  New record";
        Highway.text(g, head, width / 2.0, 26, 2.6, 0xFFFFFFFF);
        if (l.size() <= 1) {
            int x = Math.min(width - 212, (int) (width * .73) - 100), y = 50; // beside the player taking a bow
            Ui.panel(g, x, y, 200, 118);
            Highway.text(g, me.getString("grade"), x + 48, y + 44, 5, 0xFF000000 | Highway.GOLD);
            g.drawCenteredString(font, String.format("%.2f%%", me.getDouble("acc") * 100), x + 48, y + 74, Ui.TEXT);
            g.drawCenteredString(font, String.format("%,d", me.getInt("score")), x + 48, y + 90, Ui.SOFT);
            String[] n = {"Sick", "Good", "OK", "Bad", "Missed", "Best combo"}, k = {"sick", "good", "ok", "bad", "miss", "best"};
            int[] c = {Highway.CYAN, Highway.LIME, Highway.GOLD, 0xFF9A4A, Highway.RED, 0xFFFFFF};
            for (int i = 0; i < 6; i++) { g.drawString(font, n[i], x + 100, y + 14 + i * 16, 0xFF000000 | c[i], false); String s = String.valueOf(me.getInt(k[i])); g.drawString(font, s, x + 190 - font.width(s), y + 14 + i * 16, Ui.TEXT, false); }
            if (solo && Week.on() && Week.size() > 1) {
                Ui.panel(g, x, y + 122, 200, 32);
                g.drawString(font, Ui.fit(Week.name, 184), x + 8, y + 127, 0xFF000000 | Highway.CYAN, false);
                g.drawString(font, "Song " + Week.place() + " of " + Week.size(), x + 8, y + 140, Ui.SOFT, false);
                String s = String.format("%,d", Week.total);
                g.drawString(font, s, x + 192 - font.width(s), y + 140, Ui.TEXT, false);
            }
            return;
        }
        java.util.List<CompoundTag> all = new java.util.ArrayList<>();
        for (Tag t : l) all.add((CompoundTag) t);
        all.sort((a, b) -> b.getInt("score") - a.getInt("score"));
        int w = Math.min(360, width - 20), x = width / 2 - w / 2, y = 48;
        for (CompoundTag t : all) {
            Ui.panel(g, x, y, w, 20);
            if (t == me) g.fill(x, y, x + 3, y + 20, 0xFF000000 | Highway.PINK);
            if (RhythmMod.INSTRUMENTS.containsKey(t.getString("instrument"))) g.renderItem(new ItemStack(RhythmMod.INSTRUMENTS.get(t.getString("instrument"))), x + 5, y + 2);
            int c = !r.getString("mode").equals("battle") ? Ui.TEXT : t.getInt("side") == 0 ? 0xFFC8FFB8 : 0xFFFFB8B8;
            g.drawString(font, Ui.fit(t.getString("name"), w / 3), x + 26, y + 6, c, false);
            g.drawString(font, t.getString("grade"), x + w / 2, y + 6, 0xFF000000 | Highway.GOLD, false);
            g.drawString(font, String.format("%.1f%%  %d missed", t.getDouble("acc") * 100, t.getInt("miss")), x + w / 2 + 20, y + 6, Ui.SOFT, false);
            String s = String.format("%,d", t.getInt("score"));
            g.drawString(font, s, x + w - 6 - font.width(s), y + 6, Ui.TEXT, false);
            y += 22;
        }
    }
}
