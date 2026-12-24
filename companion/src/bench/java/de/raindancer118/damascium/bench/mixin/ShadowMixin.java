package de.raindancer118.damascium.bench.mixin;

import de.raindancer118.damascium.bench.GpuTimer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Times the shadow map. */
@Mixin(value = IrisRenderingPipeline.class, remap = false)
abstract class ShadowMixin {
	@Inject(method = "renderShadows", at = @At("HEAD"))
	private void bench$begin(CallbackInfo ci) {
		GpuTimer.beginPass("shadow map");
	}

	@Inject(method = "renderShadows", at = @At("RETURN"))
	private void bench$end(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
