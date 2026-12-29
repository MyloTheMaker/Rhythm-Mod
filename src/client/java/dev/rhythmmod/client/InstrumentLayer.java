package dev.rhythmmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.rhythmmod.RhythmMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws the instrument a player is playing, and the sticks, bows and mallets that go with it. */
final class InstrumentLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    InstrumentLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> r) { super(r); }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer who, float limb, float amount, float partial, float age, float yaw, float pitch) {
        Performers.P p = Performers.of(who.getUUID());
        if (p != null && !who.isInvisible()) hold(getParentModel(), p, pose, buffers, light);
    }
    static void hold(PlayerModel<?> m, Performers.P p, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!RhythmMod.INSTRUMENTS.containsKey(p.instrument)) return;
        JsonObject info = Anim.info(p.instrument);
        if (!info.has("attach")) return;
        ItemStack stack = new ItemStack(RhythmMod.INSTRUMENTS.get(p.instrument));
        Minecraft mc = Minecraft.getInstance();
        float[] move = p.pose.get("instrument");
        pose.pushPose();
        attach(m, pose, info.get("attach").getAsString());
        shift(pose, info.getAsJsonArray("position"));
        pose.translate(move[3] / 16, move[4] / 16, move[5] / 16);
        turn(pose, info.getAsJsonArray("rotation"));
        spin(pose, move[0], move[1], move[2]);
        float s = info.get("scale").getAsFloat();
        pose.scale(s, s, s);
        draw(mc, stack, mc.getItemRenderer().getModel(stack, null, null, 0), pose, buffers, light);
        pose.popPose();
        for (JsonElement e : info.getAsJsonArray("props")) {
            JsonObject o = e.getAsJsonObject();
            pose.pushPose();
            attach(m, pose, o.get("attach").getAsString());
            shift(pose, o.getAsJsonArray("position"));
            turn(pose, o.getAsJsonArray("rotation"));
            draw(mc, stack, mc.getModelManager().getModel(ResourceLocation.parse(o.get("model").getAsString())), pose, buffers, light);
            pose.popPose();
        }
    }

    private static void draw(Minecraft mc, ItemStack stack, BakedModel model, PoseStack pose, MultiBufferSource buffers, int light) {
        if (model != null) mc.getItemRenderer().render(stack, ItemDisplayContext.NONE, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, model);
    }

    /** Goes to a body part and turns the right way up: from here x is the player's right, y is up, z is behind them. */
    private static void attach(PlayerModel<?> m, PoseStack pose, String where) {
        switch (where) {
            case "ground" -> pose.translate(0, 1.5, 0);
            case "right_hand" -> { m.rightArm.translateAndRotate(pose); pose.translate(-1 / 16f, 9 / 16f, 0); }
            case "left_hand" -> { m.leftArm.translateAndRotate(pose); pose.translate(1 / 16f, 9 / 16f, 0); }
            default -> { ModelPart part = where.equals("head") ? m.head : m.body; part.translateAndRotate(pose); }
        }
        pose.mulPose(Axis.ZP.rotationDegrees(180));
    }
    private static void shift(PoseStack p, JsonArray a) { p.translate(a.get(0).getAsFloat() / 16, a.get(1).getAsFloat() / 16, a.get(2).getAsFloat() / 16); }
    private static void turn(PoseStack p, JsonArray a) { spin(p, a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()); }
    private static void spin(PoseStack p, float x, float y, float z) { p.mulPose(Axis.ZP.rotationDegrees(z)); p.mulPose(Axis.YP.rotationDegrees(y)); p.mulPose(Axis.XP.rotationDegrees(x)); }
}
