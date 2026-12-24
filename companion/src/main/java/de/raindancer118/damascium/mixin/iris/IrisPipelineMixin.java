package de.raindancer118.damascium.mixin.iris;

import de.raindancer118.damascium.lod.IrisLods;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lights what is left before Iris reads the picture. */
@Mixin(value = IrisRenderingPipeline.class, remap = false)
abstract class IrisPipelineMixin {
	/** The deferred passes read the finished image, so it has to be finished even if no terrain layer came by. */
	@Inject(method = "beginTranslucents", at = @At("HEAD"))
	private void damascium$lightLeftovers(CallbackInfo ci) {
		IrisLods.light();
	}
}
