package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.engine.AnimatedTextures;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpriteContents.InterpolationData.class)
abstract class InterpolationDataMixin {
	@Unique
	private SpriteContents damascium$contents;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void damascium$remember(SpriteContents contents, CallbackInfo ci) {
		damascium$contents = contents;
	}

	@Inject(method = "uploadInterpolatedFrame", at = @At("HEAD"), cancellable = true)
	private void damascium$blend(int x, int y, SpriteContents.Ticker ticker, CallbackInfo ci) {
		if (AnimatedTextures.blends(damascium$contents, ticker, x, y)) {
			ci.cancel();
		}
	}
}
