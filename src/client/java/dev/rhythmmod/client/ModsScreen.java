package dev.rhythmmod.client;

import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** What's installed. Mod Menu's list is used instead when it's there. */
public class ModsScreen extends Screen {
    private final Screen from;
    private final List<ModContainer> mods;
    private int scroll;
    private ModsScreen(Screen from) {
        super(Component.literal("Mods"));
        this.from = from;
        mods = FabricLoader.getInstance().getAllMods().stream().filter(m -> m.getContainingMod().isEmpty() && !List.of("java", "minecraft").contains(m.getMetadata().getId())).sorted(java.util.Comparator.comparing(m -> m.getMetadata().getName().toLowerCase())).toList();
    }
    static Screen of(Screen from) {
        if (FabricLoader.getInstance().isModLoaded("modmenu")) try { return (Screen) Class.forName("com.terraformersmc.modmenu.api.ModMenuApi").getMethod("createModsScreen", Screen.class).invoke(null, from); } catch (ReflectiveOperationException | LinkageError e) { dev.rhythmmod.RhythmMod.LOG.info("Mod Menu didn't open: {}", e.toString()); }
        return new ModsScreen(from);
    }
    @Override protected void init() { addRenderableWidget(new Ui.Flat(width / 2 - 50, height - 28, 100, 20, "Done", this::onClose).accent(Highway.PINK).on(true)); }
    @Override public void onClose() { minecraft.setScreen(from); }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) { scroll = Math.max(0, Math.min(Math.max(0, mods.size() * 26 - (height - 74)), scroll - (int) (dy * 26))); return true; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawCenteredString(font, mods.size() + " mods", width / 2, 14, Ui.TEXT);
        int w = Math.min(460, width - 24), x = (width - w) / 2, y = 34 - scroll;
        g.enableScissor(0, 34, width, height - 38);
        for (ModContainer m : mods) {
            var d = m.getMetadata();
            g.fill(x, y, x + w, y + 24, 0xC01B1830);
            g.drawString(font, d.getName(), x + 8, y + 3, Ui.TEXT, false);
            String v = d.getVersion().getFriendlyString();
            g.drawString(font, v, x + w - 8 - font.width(v), y + 3, Ui.SOFT, false);
            g.drawString(font, Ui.fit(d.getDescription().replaceAll("\\s+", " "), w - 16), x + 8, y + 13, Ui.SOFT, false);
            y += 26;
        }
        g.disableScissor();
    }
}
