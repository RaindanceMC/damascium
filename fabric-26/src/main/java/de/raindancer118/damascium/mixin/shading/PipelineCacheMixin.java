package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import de.raindancer118.damascium.shading.Described;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Whoever asks for a pipeline to draw with gets it from here. */
@Mixin(PipelineCache.class)
abstract class PipelineCacheMixin {
	@ModifyReturnValue(
			method = "get(Lcom/mojang/blaze3d/pipeline/PipelineCache$Key;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;",
			at = @At("RETURN"))
	private CompiledRenderPipeline damascium$describe(CompiledRenderPipeline compiled, PipelineCache.Key key) {
		if (compiled instanceof FrontendRenderPipeline known && known.backendRenderPipeline() instanceof Described described
				&& described.damascium$description() == null) {
			described.damascium$describe(key.pipeline(), known.uniformIndices());
		}
		return compiled;
	}
}
