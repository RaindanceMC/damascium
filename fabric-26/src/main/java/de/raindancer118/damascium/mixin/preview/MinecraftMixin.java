package de.raindancer118.damascium.mixin.preview;

import de.raindancer118.damascium.preview.Preview;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the preview before the frame that shows it. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "renderFrame", at = @At("HEAD"))
	private void damascium$drawPreview(CallbackInfo ci) {
		Preview.frame();
	}
}
