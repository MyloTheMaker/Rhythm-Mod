package dev.rhythmmod.client.mixin;

import dev.rhythmmod.client.EncoreTitle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Our main menu wherever the game's own would come up. */
@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void rhythmmod$title(Screen s, CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        if (EncoreTitle.wanted(mc, s)) { ci.cancel(); mc.setScreen(new EncoreTitle()); }
    }
}
