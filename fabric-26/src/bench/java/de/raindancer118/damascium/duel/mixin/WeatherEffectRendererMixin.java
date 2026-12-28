package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Duel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Takes a picture without rain and snow while they go on, see {@link Duel#isRainless}. */
@Mixin(WeatherEffectRenderer.class)
abstract class WeatherEffectRendererMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void duel$leaveOut(CallbackInfo ci) {
		if (Duel.isRainless) {
			ci.cancel();
		}
	}
}
