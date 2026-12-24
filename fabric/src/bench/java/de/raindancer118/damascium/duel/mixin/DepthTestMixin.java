package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.GpuTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Measures the smaller copies of the depth. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.DepthTest")
abstract class DepthTestMixin {
	@Inject(method = "look", at = @At("HEAD"))
	private void duel$look(CallbackInfo ci) {
		GpuTimer.beginPass("pyramid");
	}

	@Inject(method = "look", at = @At("RETURN"))
	private void duel$looked(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
