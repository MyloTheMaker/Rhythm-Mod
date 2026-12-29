package dev.rhythmmod.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Finds songs on the internet and brings them straight in. */
public class BrowseScreen extends Screen implements Pad.Spots {
    private static final int ROW = 24;
    private static int tab;
    private static String text = "";

    private final Screen from;
    private EditBox box;
    private List<Online.Item> items = new ArrayList<>();
    private Online.Item chosen;
    private String said = "";
    private boolean loading, more, asked;
    private int page, scroll, ask, left, top, bottom, listW, right, rightW;
    /** a second click for mods with grown-up content */
    private Online.Item sure;
    /** which of its files is on top */
    private int first;
    private boolean broken;
    private Online.Item heard;
    @Override public List<int[]> spots() { List<int[]> l = new ArrayList<>(); if (site() != null) for (int i = 0; i < items.size(); i++) { int y = top + 1 + i * ROW - scroll; if (y >= top - 2 && y + ROW <= bottom + 2) l.add(new int[]{left + 2, y, listW - 6, ROW}); } return l; }

    BrowseScreen(Screen from) { super(Component.literal("Find songs")); this.from = from; }
    private Online.Site site() { return tab < Online.SITES.size() ? Online.SITES.get(tab) : null; }

    @Override protected void init() {
        left = 8; top = 78; bottom = height - 34;
        listW = (int) (width * .52);
        right = left + listW + 10;
        rightW = width - right - 8;
        int n = Online.SITES.size() + 1, row = (n + 1) / 2, w = (width - 16 - (row - 1) * 4) / row;
        for (int i = 0; i < n; i++) { int k = i; addRenderableWidget(new Ui.Flat(left + i % row * (w + 4), 8 + i / row * 21, w, 18, i < n - 1 ? Online.SITES.get(i).name : "More sites", () -> { if (tab == k) return; tab = k; clear(); find(0); rebuildWidgets(); }).accent(Highway.PINK).on(tab == i)); }
        addRenderableWidget(new Ui.Flat(width - 108, height - 28, 100, 20, "Back", this::onClose));
        if (site() == null) {
            int y = 54, bw = Math.min(150, width / 3);
            for (String[] l : Online.LINKS) { if (y > height - 42) break; addRenderableWidget(new Ui.Flat(left, y, bw, 18, l[0], () -> ConfirmLinkScreen.confirmLinkNow(this, l[2])).accent(Highway.CYAN)); y += 21; }
            return;
        }
        box = addRenderableWidget(new EditBox(font, left, 56, listW - 58, 16, Component.literal("Search")));
        box.setHint(Component.literal("Search, then press Enter"));
        box.setMaxLength(80);
        box.setValue(text);
        box.setResponder(s -> text = s);
        addRenderableWidget(new Ui.Flat(left + listW - 54, 56, 54, 16, "Search", () -> find(0)).accent(Highway.LIME));
        if (chosen != null) {
            int y = top + 58;
            int fit = Math.max(1, (height - 100 - y) / 23), all = chosen.files == null ? 0 : chosen.files.size();
            if (first >= all) first = 0;
            if (all > fit) addRenderableWidget(new Ui.Flat(right, top + 36, rightW, 16, "Files " + (first + 1) + " to " + Math.min(all, first + fit) + " of " + all + ". Show more", () -> { first = first + fit >= chosen.files.size() ? 0 : first + fit; rebuildWidgets(); }));
            if (all > 0) for (Online.FileInfo f : chosen.files.subList(first, Math.min(all, first + fit))) {
                Online.Item it = chosen;
                addRenderableWidget(new Ui.Flat(right, y, rightW, 20, chosen.mature && sure != chosen ? "Has mature content. Show the files?" : "Get " + (chosen.files.size() == 1 ? "it" : f.name()) + (f.size() > 0 ? "  (" + Online.size(f.size()) + ")" : ""), () -> {
                    if (it.mature && sure != it) { sure = it; rebuildWidgets(); return; }
                    said = "";
                    Online.download(site(), it, f, err -> { said = err == null ? "" : err; if (minecraft.screen == this) rebuildWidgets(); });
                    rebuildWidgets();
                }).accent(Highway.PINK).on(true).enabled(!Online.busy()).tip(f.note().isBlank() ? f.name() : f.name() + "\n" + f.note()));
                y += 23;
                if (chosen.mature && sure != chosen) break;
            }
            boolean hear = !chosen.sound.isBlank() && !chosen.mature;
            if (hear) addRenderableWidget(new Ui.Flat(right, height - 56, (rightW - 4) / 2, 18, Preview.playing().equals(chosen.sound) || heard == chosen ? "Stop" : "Listen", () -> { if (heard == chosen) { heard = null; Preview.stop(); } else { heard = chosen; String u = chosen.sound; Preview.want(u, () -> List.of(new SongPlayer.Track(null, Online.listen(u))), 0); } rebuildWidgets(); }).accent(Highway.LIME));
            if (!chosen.page.isBlank()) addRenderableWidget(new Ui.Flat(hear ? right + (rightW + 4) / 2 : right, height - 56, hear ? (rightW - 4) / 2 : rightW, 18, "Open its page", () -> ConfirmLinkScreen.confirmLinkNow(this, chosen.page)));
        }
        if (chosen == null && broken) addRenderableWidget(new Ui.Flat(right, top + 16, rightW, 18, "Open the website instead", () -> ConfirmLinkScreen.confirmLinkNow(this, site().home)));
        if (Online.busy()) addRenderableWidget(new Ui.Flat(right, height - 28, rightW - 104, 20, "Stop the download", Online::cancel).accent(Highway.RED));
        if (!asked) find(0);
    }

    private void clear() { items = new ArrayList<>(); chosen = null; scroll = 0; more = false; said = ""; }
    private void find(int p) {
        Online.Site s = site();
        if (s == null) return;
        asked = true;
        if (p == 0) { boolean had = chosen != null; clear(); if (had) rebuildWidgets(); }
        page = p;
        broken = false;
        loading = true;
        int k = ++ask;
        String q = text.trim();
        Online.ask(() -> Demo.ON ? Demo.samples() : s.search(q, p), (r, err) -> {
            if (k != ask) return; // something else was asked meanwhile
            loading = false;
            if (r == null) { said = site().name + ": " + err; more = false; broken = true; rebuildWidgets(); return; }
            items.addAll(r.items());
            more = r.more();
            if (items.isEmpty()) said = "Nothing found";
        });
    }
    private void choose(Online.Item i) {
        chosen = i;
        heard = null;
        Preview.stop();
        first = 0;
        said = "";
        if (i.files == null) {
            Online.Site s = site();
            Online.ask(() -> s.files(i), (l, err) -> { i.files = l; if (l == null || l.isEmpty()) said = err == null ? "It has no files the mod can use. Look at its page." : err; if (minecraft != null && minecraft.screen == this && chosen == i) rebuildWidgets(); });
        }
        rebuildWidgets();
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && box != null && box.isFocused()) { find(0); return true; }
        return super.keyPressed(key, scan, mods);
    }
    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (site() == null || mx < left || mx > left + listW || my < top || my > bottom) return false;
        int i = (int) (my - top - 1 + scroll) / ROW;
        if (i < 0 || i >= items.size()) return false;
        choose(items.get(i));
        return true;
    }
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (site() == null || mx > left + listW) return super.mouseScrolled(mx, my, dx, dy);
        int most = Math.max(0, items.size() * ROW - (bottom - top) + 2 + (more ? ROW : 0));
        scroll = (int) Math.max(0, Math.min(most, scroll - dy * ROW * 2));
        if (more && !loading && scroll >= most - ROW * 2) find(page + 1);
        return true;
    }
    @Override public void onClose() { minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        if (site() == null) {
            int y = 54, x = left + Math.min(150, width / 3) + 10;
            for (String[] l : Online.LINKS) { if (y > height - 42) break; g.drawString(font, Ui.fit(l[1], width - x - 8), x, y + 5, Ui.SOFT, false); y += 21; }
            g.drawString(font, Ui.fit("Drop what you download onto the song menu.", width - 130), left, height - 22, 0xFF000000 | Highway.LIME, false);
            return;
        }
        Ui.panel(g, left, top, listW, bottom - top);
        g.enableScissor(left + 1, top + 1, left + listW - 1, bottom - 1);
        for (int i = 0; i < items.size(); i++) {
            int y = top + 1 + i * ROW - scroll;
            if (y < top - ROW || y > bottom) continue;
            Online.Item it = items.get(i);
            boolean on = it == chosen, hot = mx > left && mx < left + listW && my >= y && my < y + ROW && my > top && my < bottom;
            if (on || hot) g.fill(left + 1, y, left + listW - 1, y + ROW, on ? 0xFF3A2A55 : 0xFF292443);
            if (on) g.fill(left + 1, y, left + 4, y + ROW, 0xFF000000 | Highway.PINK);
            g.drawString(font, Ui.fit(it.title, listW - 14), left + 9, y + 4, Ui.TEXT, false);
            g.drawString(font, Ui.fit((it.by.isBlank() ? "" : it.by + "   ") + it.info, listW - 14), left + 9, y + 14, 0xFF7F79A3, false);
        }
        int end = top + 6 + items.size() * ROW - scroll;
        if (loading) g.drawCenteredString(font, "Looking" + ".".repeat((int) (System.currentTimeMillis() / 300 % 4)), left + listW / 2, end + 4, Ui.SOFT);
        else if (more) g.drawCenteredString(font, "Scroll for more", left + listW / 2, end + 4, 0xFF7F79A3);
        g.disableScissor();
        g.drawString(font, Ui.fit(site().about, listW + 40), left, height - 22, 0xFF7F79A3, false);
        if (chosen != null) {
            int y = top;
            for (var l : font.split(Component.literal(chosen.title), rightW)) { if (y > top + 20) break; g.drawString(font, l, right, y, Ui.TEXT, false); y += 10; }
            g.drawString(font, Ui.fit(chosen.by, rightW), right, y + 2, Ui.SOFT, false);
            g.drawString(font, Ui.fit(chosen.info, rightW), right, y + 13, 0xFF7F79A3, false);
            if (chosen.files != null && chosen.files.isEmpty()) g.drawString(font, Ui.fit("The file has to come from its page", rightW), right, top + 62, Ui.SOFT, false);
            if (chosen.files == null && said.isEmpty()) g.drawString(font, "Asking for its files...", right, top + 62, Ui.SOFT, false);
        } else if (items.isEmpty() && !loading) g.drawString(font, "Pick a song on the left", right, top, Ui.SOFT, false);
        String s = said;
        int c = Highway.RED;
        if (Online.busy()) { s = "Downloading " + Online.downloading + "  " + (int) (Online.progress * 100) + "%"; c = Highway.LIME; }
        else if (s.isEmpty()) { List<String> news = new ArrayList<>(Library.NEWS); if (!news.isEmpty()) { s = news.get(news.size() - 1); c = Highway.LIME; } }
        if (!s.isEmpty()) {
            var lines = font.split(Component.literal(s), rightW);
            int n = Math.min(3, lines.size()), y = height - 62 - n * 10;
            for (int i = 0; i < n; i++) g.drawString(font, lines.get(i), right, y + i * 10, 0xFF000000 | c, false);
        }
        if (Online.busy()) { g.fill(right, height - 60, right + rightW, height - 58, Ui.LINE); g.fill(right, height - 60, right + (int) (rightW * Online.progress), height - 58, 0xFF000000 | Highway.LIME); }
    }
}
