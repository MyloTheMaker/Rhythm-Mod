package dev.rhythmmod.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Song;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;

/** Somebody in one of the arcade styles: any skin, and arms and legs that go where they're told. */
final class Puppet {
    enum Prop { NONE, GLOVES, RACKET }
    private static final PlayerModel<?>[] MODELS = new PlayerModel<?>[2];

    /** where arms and legs point, in radians: x forward is less than 0, z is to the side */
    float rightArm, leftArm, rightArmZ, leftArmZ, rightLeg, leftLeg, headX, headY;
    /** the whole of them, in degrees: how far they lean forward, and over to the side */
    double lean, tip;
    Prop prop = Prop.NONE;
    int color = 0xE8433F;
    float red = 1, green = 1, blue = 1;

    static PlayerSkin me() { Minecraft mc = Minecraft.getInstance(); return mc.player != null ? mc.player.getSkin() : mc.getSkinManager().getInsecureSkin(mc.getGameProfile()); }
    static PlayerSkin of(Session.Player p) {
        if (p == null || p.me) return me();
        var c = Minecraft.getInstance().getConnection();
        var i = c == null || p.bot ? null : c.getPlayerInfo(p.id);
        PlayerSkin s = i != null ? i.getSkin() : Npc.skinOf(p.singer.isEmpty() ? p.name : p.singer);
        return s != null ? s : Npc.skinOf(Npc.BOT);
    }
    /** Who's on the other side: somebody who's really there, or whoever the song says. */
    static String rival(Song song, Session.Player p, double t) {
        String s = "";
        for (Cue c : song.cues) if (c.type().equals("rival") && (s.isEmpty() || c.time() <= t) && Npc.skinOf(c.text()) != null) s = c.text();
        return s.isEmpty() ? Npc.BOT : s;
    }

    /** Feet at x, y; size = pixels a block is high; turn = degrees: 0 looks at you, 90 to the right, 180 away. */
    void draw(GuiGraphics g, PlayerSkin skin, double x, double y, double size, double turn) {
        if (skin == null || size < 2) return;
        int k = skin.model() == PlayerSkin.Model.SLIM ? 1 : 0;
        if (MODELS[k] == null) MODELS[k] = new PlayerModel<AbstractClientPlayer>(Minecraft.getInstance().getEntityModels().bakeLayer(k == 1 ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), k == 1);
        PlayerModel<?> m = MODELS[k];
        m.young = false;
        for (ModelPart q : new ModelPart[]{m.head, m.hat, m.body, m.jacket, m.rightArm, m.leftArm, m.rightSleeve, m.leftSleeve, m.rightLeg, m.leftLeg, m.rightPants, m.leftPants}) q.resetPose();
        m.rightArm.xRot = rightArm; m.rightArm.zRot = rightArmZ; m.leftArm.xRot = leftArm; m.leftArm.zRot = leftArmZ;
        m.rightLeg.xRot = rightLeg; m.leftLeg.xRot = leftLeg; m.head.xRot = headX; m.head.yRot = headY;
        m.hat.copyFrom(m.head); m.rightSleeve.copyFrom(m.rightArm); m.leftSleeve.copyFrom(m.leftArm); m.rightPants.copyFrom(m.rightLeg); m.leftPants.copyFrom(m.leftLeg);
        g.flush();
        g.setColor(red, green, blue, 1);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 250); // in front of the picture behind them, also when they fall over backwards
        pose.scale((float) size, (float) size, (float) -size);
        pose.mulPose(Axis.ZP.rotationDegrees((float) (180 + tip)));
        pose.mulPose(Axis.XP.rotationDegrees(-6));
        pose.mulPose(Axis.YP.rotationDegrees((float) turn));
        pose.scale(-.9375f, -.9375f, .9375f);
        pose.mulPose(Axis.XP.rotationDegrees((float) lean));
        pose.translate(0, -1.501f, 0);
        Lighting.setupForEntityInInventory();
        m.renderToBuffer(pose, g.bufferSource().getBuffer(RenderType.entityTranslucent(skin.texture())), 0xF000F0, OverlayTexture.NO_OVERLAY, -1);
        g.flush();
        if (prop != Prop.NONE) {
            VertexConsumer b = g.bufferSource().getBuffer(RenderType.debugQuads());
            for (int s = 0; s < (prop == Prop.GLOVES ? 2 : 1); s++) {
                pose.pushPose();
                (s == 0 ? m.rightArm : m.leftArm).translateAndRotate(pose);
                float cx = s == 0 ? -1 : 1;
                if (prop == Prop.GLOVES) { cube(pose, b, cx - 2.9f, 6.6f, -2.9f, cx + 2.9f, 11.6f, 3.1f, color); cube(pose, b, cx - 2.5f, 5.2f, -2.5f, cx + 2.5f, 6.7f, 2.5f, 0xF2EEE4); }
else { cube(pose, b, cx - .6f, 9, -7, cx + .6f, 10.2f, 1.5f, 0x4A3326); cube(pose, b, cx - 3.6f, 9.1f, -15.5f, cx + 3.6f, 10.1f, -7, color); cube(pose, b, cx - 2.7f, 8.9f, -14.6f, cx + 2.7f, 10.3f, -7.9f, 0xF4F0E0); }
                pose.popPose();
            }
            g.flush();
        }
        pose.popPose();
        Lighting.setupFor3DItems();
        g.setColor(1, 1, 1, 1);
        RenderSystem.clear(256, Minecraft.ON_OSX); // what's drawn next goes on top
    }
    private static void cube(PoseStack p, VertexConsumer b, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        float s = 1 / 16f; x0 *= s; y0 *= s; z0 *= s; x1 *= s; y1 *= s; z1 *= s;
        face(p, b, c, 1f, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0); face(p, b, c, 1f, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        face(p, b, c, .78f, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0); face(p, b, c, .78f, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
        face(p, b, c, .9f, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1); face(p, b, c, .6f, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
    }
    private static void face(PoseStack p, VertexConsumer b, int c, float k, float... v) { int q = 0xFF000000 | Highway.tint(c, k); for (int i = 0; i < 12; i += 3) b.addVertex(p.last().pose(), v[i], v[i + 1], v[i + 2]).setColor(q); }
}
