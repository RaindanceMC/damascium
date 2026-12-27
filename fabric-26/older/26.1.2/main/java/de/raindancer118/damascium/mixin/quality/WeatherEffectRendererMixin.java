package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rain and its splashes can be switched off. */
@Mixin(WeatherEffectRenderer.class)
abstract class WeatherEffectRendererMixin {
	/** The state was reset after the last frame, so nothing is drawn. */
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void damascium$rain(CallbackInfo ci) {
		if (!Settings.get().rain) {
			ci.cancel();
		}
	}

	@WrapWithCondition(
			method = "tickRainParticles",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
	private boolean damascium$splash(ClientLevel level, ParticleOptions kind, double x, double y, double z, double speedX, double speedY,
			double speedZ) {
		return Settings.get().rainSplashes;
	}
}
