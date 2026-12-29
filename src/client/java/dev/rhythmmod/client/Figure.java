package dev.rhythmmod.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Somebody playing an instrument on a menu, without a world around them. */
final class Figure {
    private final UUID id = UUID.randomUUID();
    private final String who;
    final Performers.P p;
    private PlayerModel<AbstractClientPlayer> model;
    private PlayerSkin.Model kind;

    /** who = null for the one at the keyboard */
    Figure(String who, String instrument, double bpm) { this.who = who; p = Performers.start(id, instrument, bpm, 4, who == null ? PoseSet.of(instrument) : new PoseSet()); }
    void hit(int lane, boolean hold) { Performers.hit(id, lane, hold); }
    void letGo(int lane) { Performers.release(id, lane); }
    void close() { Performers.stop(id); }

    /** Feet at x, y; size = pixels a block is high; turn = degrees to their left; bright = 0 to 1 */
    void draw(GuiGraphics g, double x, double y, double z, double size, double turn, double bright, double beat) {
        Minecraft mc = Minecraft.getInstance();
        PlayerSkin skin = who == null ? mc.getSkinManager().getInsecureSkin(mc.getGameProfile()) : Npc.skinOf(who);
        if (skin == null) return;
        if (model == null || kind != skin.model()) {
            kind = skin.model();
            boolean slim = kind == PlayerSkin.Model.SLIM;
            model = new PlayerModel<>(mc.getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
            model.young = false;
        }
        if (who == null) {
            var o = mc.options;
            model.hat.visible = o.isModelPartEnabled(PlayerModelPart.HAT);
            model.jacket.visible = o.isModelPartEnabled(PlayerModelPart.JACKET);
            model.leftSleeve.visible = o.isModelPartEnabled(PlayerModelPart.LEFT_SLEEVE);
            model.rightSleeve.visible = o.isModelPartEnabled(PlayerModelPart.RIGHT_SLEEVE);
            model.leftPants.visible = o.isModelPartEnabled(PlayerModelPart.LEFT_PANTS_LEG);
            model.rightPants.visible = o.isModelPartEnabled(PlayerModelPart.RIGHT_PANTS_LEG);
        }
        Poses.apply(model, Performers.pose(p, beat));
        g.flush();
        g.setColor((float) bright, (float) bright, (float) bright, 1);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale((float) size, (float) size, (float) -size);
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(-6));
        pose.mulPose(Axis.YP.rotationDegrees((float) turn));
        pose.scale(-.9375f, -.9375f, .9375f);
        pose.translate(0, -1.501f, 0);
        Lighting.setupForEntityInInventory();
        model.renderToBuffer(pose, g.bufferSource().getBuffer(RenderType.entityTranslucent(skin.texture())), 0xF000F0, OverlayTexture.NO_OVERLAY, -1);
        InstrumentLayer.hold(model, p, pose, g.bufferSource(), 0xF000F0);
        g.flush();
        pose.popPose();
        Lighting.setupFor3DItems();
        g.setColor(1, 1, 1, 1);
    }
}
