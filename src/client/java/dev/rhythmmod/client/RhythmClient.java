package dev.rhythmmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rhythmmod.Chunk;
import dev.rhythmmod.Msg;
import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.client.devices.KeyLights;
import dev.rhythmmod.client.devices.Wii;
import dev.rhythmmod.client.experimental.HatLink;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.glfw.GLFW;

public final class RhythmClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        Config.load();
        PoseSet.load();
        dev.rhythmmod.song.imports.Bundle.unpacker = Unpack::unpack;
        // backslash: free in ChaosSuper, HeroVR and DeltaItems
        KeyMapping menu = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.rhythmmod.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_BACKSLASH, "key.categories.rhythmmod"));
        RhythmMod.openMenu = (instrument, stage) -> {
            if (instrument != null) Config.now.instrument = instrument;
            Minecraft.getInstance().setScreen(Session.lobby != null && !Session.lobby.getString("mode").equals("solo") ? new LobbyScreen() : new HomeScreen(stage));
        };
        ClientPlayNetworking.registerGlobalReceiver(Msg.TYPE, (m, c) -> Session.receive(m));
        ClientPlayNetworking.registerGlobalReceiver(Chunk.TYPE, (m, c) -> Session.chunk(m));
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(() -> { Session.lobby = null; Session.stop(); Performers.clear(); Stagehand.forget(); }));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.consumeClick()) RhythmMod.openMenu.open(null, null);
            Session.tick();
            Stagehand.tick(mc);
            if (Demo.ON) Demo.tick(mc);
        });
        WorldRenderEvents.START.register(c -> { Pad.frame(); Pad.menu(Minecraft.getInstance()); Session.frame(); Preview.frame(); Theme.frame(); HatLink.draw(); KeyLights.frame(); });
        HudRenderCallback.EVENT.register((g, d) -> audience(g));

        List<ResourceLocation> props = new ArrayList<>();
        for (String p : new String[]{"bow", "drumstick", "mallet", "maraca", "hand_bell"}) props.add(RhythmMod.id("prop/" + p));
        ModelLoadingPlugin.register(c -> c.addModels(props));
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> { if (renderer instanceof PlayerRenderer r) { helper.register(new InstrumentLayer(r)); helper.register(new AuraLayer(r)); } });
        ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
            // without a world nothing else gives these their turn
            ScreenEvents.beforeRender(s).register((x, g, mx, my, d) -> { if (mc.level == null) { Pad.frame(); Pad.menu(mc); Preview.frame(); Theme.frame(); KeyLights.frame(); } });
            if (s.getClass() == net.minecraft.client.gui.screens.TitleScreen.class) net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(s).add(net.minecraft.client.gui.components.Button.builder(net.minecraft.network.chat.Component.literal("Encore menu"), b -> mc.setScreen(new EncoreTitle())).bounds(4, 4, 84, 20).build());
        });
        ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> { ScreenEvents.afterRender(s).register((x, g, mx, my, d) -> Pad.draw(g, x)); if (s.getClass().getName().startsWith("dev.rhythmmod.")) { ScreenMouseEvents.beforeMouseClick(s).register((x, mx, my, b) -> { if (!Pad.justNow()) Pad.keyboard(); }); ScreenKeyboardEvents.beforeKeyPress(s).register((x, k, c, m) -> { if (!Pad.justNow()) Pad.keyboard(); }); } });
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public ResourceLocation getFabricId() { return RhythmMod.id("animations"); }
            @Override public void onResourceManagerReload(ResourceManager m) { Anim.clear(); Scene.reload(); }
        });
        Library.start();
        if (Config.now.hat) HatLink.set(true);
        if (Config.now.keyLights) KeyLights.set(true);
        Wii.start();
    }

    public static boolean themed() { return Theme.on(); }

    /** What people who are watching see: the song and the scores, out of the way. */
    private static void audience(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!Session.watching || Session.song == null || !Session.on || mc.options.hideGui) return;
        int y = 8;
        g.drawString(mc.font, "♪ " + Session.song.title, 8, y, 0xFFFFFFFF, true);
        for (Session.Player p : Session.players.values()) { y += 11; g.drawString(mc.font, p.name + "  " + String.format("%,d", p.score) + (p.combo > 9 ? "  x" + p.combo : ""), 8, y, Session.mode.equals("battle") ? p.side == 0 ? 0xFFC8FFB8 : 0xFFFFB8B8 : 0xFFD8D8E8, true); }
        String l = Session.song.lyricAt(Session.time());
        if (!l.isEmpty()) g.drawCenteredString(mc.font, l, g.guiWidth() / 2, g.guiHeight() - 72, 0xFFFFFFFF);
    }
}
