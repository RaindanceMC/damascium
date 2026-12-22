package de.raindancer118.damascium.duel.mixin;

import net.minecraft.client.renderer.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Water never shows the same frame in two launches. For comparing pictures it stands still. */
@Mixin(TextureAtlas.class)
abstract class TextureAtlasMixin {
	@Inject(method = "cycleAnimationFrames", at = @At("HEAD"), cancellable = true)
	private void duel$still(CallbackInfo ci) {
		if (Boolean.getBoolean("duel.count")) {
			ci.cancel();
		}
	}
}
