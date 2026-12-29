package dev.rhythmmod.client;

import dev.rhythmmod.song.Talk;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Write what's said around the songs of a week. */
public class StoryScreen extends Screen {
    private static final String HINT = "Vee: Is this thing on?\nYou: Loud and clear!\nA line without a name is the narrator.\n\n== after the song ==\nVee: Not bad.";
    private final Screen from;
    private final List<Library.Entry> songs;
    private final int color;
    private int at;
    private String text = "", saved = "";
    private MultiLineEditBox box;
    private boolean failed;

    StoryScreen(Screen from, List<Library.Entry> songs, int color) { super(Component.literal("Story")); this.from = from; this.songs = songs; this.color = color; load(); }
    private Library.Entry song() { return songs.get(at); }
    private void load() { text = saved = Stories.text(song()).replace("\r", ""); }
    private boolean save() { if (text.equals(saved)) return true; failed = !Stories.save(song(), text); if (!failed) saved = text; return !failed; }

    @Override protected void init() {
        int w = Math.min(560, width - 20), x = (width - w) / 2;
        addRenderableWidget(new Ui.Pick(x, 28, w, "Song", () -> (at + 1) + ". " + song().song().title, d -> { if (!save()) return; at = Ui.wrap(at + d, songs.size()); load(); rebuildWidgets(); }));
        box = addRenderableWidget(new MultiLineEditBox(font, x, 50, w, height - 136, Component.literal(HINT), Component.literal("Story")));
        box.setCharacterLimit(200_000);
        box.setValue(text);
        box.setValueListener(s -> text = s);
        int y = height - 28, b = (w - 12) / 4;
        addRenderableWidget(new Ui.Flat(x, y, b, 20, "Try before", () -> show(true)).accent(Highway.LIME));
        addRenderableWidget(new Ui.Flat(x + b + 4, y, b, 20, "Try after", () -> show(false)).accent(Highway.LIME));
        addRenderableWidget(new Ui.Flat(x + 2 * (b + 4), y, b, 20, "Folder", () -> { if (save()) try { java.nio.file.Files.createDirectories(Stories.folder(song())); Util.getPlatform().openFile(Stories.folder(song()).toFile()); } catch (java.io.IOException ignored) {} }).tip("Put PNG pictures in here to use them as portraits"));
        addRenderableWidget(new Ui.Flat(x + 3 * (b + 4), y, b, 20, "Done", this::onClose).accent(Highway.PINK).on(true));
        setInitialFocus(box);
    }
    private void show(boolean before) {
        save();
        Talk t = Talk.parse(text);
        List<Talk.Line> l = before ? t.before : t.after;
        if (!l.isEmpty()) minecraft.setScreen(new TalkScreen(t, l, Stories.folder(song()), color, () -> minecraft.setScreen(this)));
    }
    @Override public void onClose() { if (save()) minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawCenteredString(font, "Story", width / 2, 12, Ui.TEXT);
        int w = Math.min(560, width - 20), x = (width - w) / 2, y = height - 80;
        String[] help = failed ? new String[]{"It couldn't be saved. Is the disk full?"} : new String[]{"Name: what they say. Without a name it's the narrator. \"You\" is whoever plays, {you} is their name.", "== after the song ==  starts what's said when it's over.", "Name [angry]: a mood.   @face Name [angry] = angry.png  a portrait from the folder.   @right Name  stands on your side."};
        for (String s : help) for (var l : font.split(Component.literal(s), w)) { g.drawString(font, l, x, y, failed ? 0xFFFF6B6B : Ui.SOFT, false); y += 10; }
    }
}
