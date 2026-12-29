package dev.rhythmmod.client.mixin;

import dev.rhythmmod.client.RhythmClient;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game's menu music waits while ours plays. */
@Mixin(MusicManager.class)
public class MusicMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void rhythmmod$ours(CallbackInfo ci) { if (RhythmClient.themed()) ci.cancel(); }
}
