package dev.rhythmmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Energy running over somebody: in Overdrive, or after a song turned them into somebody else. */
final class AuraLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/creeper/creeper_armor.png");
    AuraLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> r) { super(r); }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer who, float limb, float amount, float partial, float age, float yaw, float pitch) {
        Performers.P p = Performers.of(who.getUUID());
        if (p == null || p.aura == 0 || who.isInvisible()) return;
        double since = (System.nanoTime() - p.auraAt) / 1e9;
        float k = (float) (.5 + .5 * Math.exp(-since * 2.2)), t = age * .012f, s = (float) (1.07 + .5 * Math.exp(-since * 5));
        int c = 0xFF000000 | Highway.tint(p.aura, k);
        pose.pushPose();
        pose.translate(0, .7, 0);
        pose.scale(s, s, s);
        pose.translate(0, -.7, 0);
        getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.energySwirl(TEXTURE, t % 1, t * .7f % 1)), 0xF000F0, OverlayTexture.NO_OVERLAY, c);
        pose.popPose();
    }
}
