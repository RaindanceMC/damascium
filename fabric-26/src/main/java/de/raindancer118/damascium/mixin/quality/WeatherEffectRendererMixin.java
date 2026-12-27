package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rain can be switched off. */
@Mixin(WeatherEffectRenderer.class)
abstract class WeatherEffectRendererMixin {
	/** The state was reset after the last frame, so nothing is drawn. */
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void damascium$rain(CallbackInfo ci) {
		if (!Settings.get().rain) {
			ci.cancel();
		}
	}
}
