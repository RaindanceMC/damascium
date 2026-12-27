package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import de.raindancer118.damascium.shading.Described;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Whoever asks for a pipeline to draw with gets it from here. */
@Mixin(PipelineCache.class)
abstract class PipelineCacheMixin {
	@ModifyReturnValue(method = "get", at = @At("RETURN"))
	private CompiledRenderPipeline damascium$describe(CompiledRenderPipeline compiled, @Local(argsOnly = true) RenderPipeline description) {
		if (compiled instanceof FrontendRenderPipeline known && known.backendRenderPipeline() instanceof Described described
				&& described.damascium$description() == null) {
			described.damascium$describe(description, known.uniformIndices());
		}
		return compiled;
	}
}
