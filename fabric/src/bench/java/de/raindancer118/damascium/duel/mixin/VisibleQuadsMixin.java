package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.GpuTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Measures the test of every quad, for the terrain nearby and the far one. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.VisibleQuads")
abstract class VisibleQuadsMixin {
	@Unique
	private static final boolean duel$COUNT = Boolean.getBoolean("duel.count");

	@Inject(method = "pick", at = @At("HEAD"))
	private void duel$pick(CallbackInfo ci) {
		GpuTimer.beginPass("pick");
	}

	@Inject(method = "pick", at = @At("RETURN"))
	private void duel$picked(CallbackInfo ci) {
		GpuTimer.endPass();
	}

	/** Too fine for the clock, the queries themselves would cost more than the passes. */
	@Inject(method = "drawIndirect", at = @At("HEAD"))
	private static void duel$step(long offset, int draws, CallbackInfo ci) {
		if (duel$COUNT) {
			GpuTimer.beginPass(draws + " draws");
		}
	}

	@Inject(method = "drawIndirect", at = @At("RETURN"))
	private static void duel$stepDone(CallbackInfo ci) {
		if (duel$COUNT) {
			GpuTimer.endPass();
		}
	}
}
