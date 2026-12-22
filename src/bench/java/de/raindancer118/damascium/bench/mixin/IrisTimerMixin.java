package de.raindancer118.damascium.bench.mixin;

import de.raindancer118.damascium.bench.Bench;
import net.irisshaders.iris.uniforms.SystemTimeUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freezes shader time while a picture is taken, so two variants draw the same waves and clouds. */
@Mixin(value = SystemTimeUniforms.Timer.class, remap = false)
abstract class IrisTimerMixin {
	@Shadow
	private float frameTimeCounter;
	@Shadow
	private float lastFrameTime;

	@Inject(method = "beginFrame", at = @At("RETURN"))
	private void bench$freeze(long start, CallbackInfo ci) {
		if (Bench.frozen) {
			this.frameTimeCounter = 100;
			this.lastFrameTime = 0.02f;
		}
	}
}
