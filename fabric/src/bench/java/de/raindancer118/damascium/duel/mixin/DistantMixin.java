package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.GpuTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What the terrain of Distant Horizons costs, whoever draws it. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.ClientApi", remap = false)
abstract class DistantMixin {
	@Inject(method = "renderLods()V", at = @At("HEAD"), require = 0)
	private void duel$begin(CallbackInfo ci) {
		GpuTimer.beginPass("far terrain");
	}

	@Inject(method = "renderLods()V", at = @At("RETURN"), require = 0)
	private void duel$end(CallbackInfo ci) {
		GpuTimer.endPass();
	}

	@Inject(method = "renderDeferredLodsForShaders()V", at = @At("HEAD"), require = 0)
	private void duel$beginWater(CallbackInfo ci) {
		GpuTimer.beginPass("far water");
	}

	@Inject(method = "renderDeferredLodsForShaders()V", at = @At("RETURN"), require = 0)
	private void duel$endWater(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
