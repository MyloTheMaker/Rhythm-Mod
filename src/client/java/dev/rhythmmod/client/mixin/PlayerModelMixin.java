package dev.rhythmmod.client.mixin;

import dev.rhythmmod.client.Poses;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Playing an instrument decides the whole pose; everybody else's model is put back first. */
@Mixin(PlayerModel.class)
public class PlayerModelMixin {
    @Unique private boolean rhythmmod$moved;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void rhythmmod$reset(LivingEntity e, float limb, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        if (rhythmmod$moved) { Poses.reset((PlayerModel<?>) (Object) this); rhythmmod$moved = false; }
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void rhythmmod$play(LivingEntity e, float limb, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        if (Poses.apply((PlayerModel<?>) (Object) this, e)) rhythmmod$moved = true;
    }
}
