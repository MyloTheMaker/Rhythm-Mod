package dev.rhythmmod.client.mixin;

import dev.rhythmmod.client.StageCamera;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The stage camera. Runs after other mods' cameras (priority), so nothing fights over the view during a song. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow private boolean detached;

    @Inject(method = "setup", at = @At("TAIL"))
    private void rhythmmod$stage(BlockGetter level, Entity entity, boolean thirdPerson, boolean mirrored, float partial, CallbackInfo ci) {
        double[] c = StageCamera.place(partial);
        if (c == null) return;
        detached = true;
        setRotation((float) c[3], (float) c[4]);
        setPosition(c[0], c[1], c[2]);
    }
}
