package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.PipelineCache;
import de.raindancer118.damascium.engine.Pipelines;
import java.util.stream.Stream;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Has our pipelines compiled together with those of Minecraft. */
@Mixin(RenderPipelines.class)
abstract class RenderPipelinesMixin {
	@ModifyReturnValue(method = "dynamicPipelinesToPrecompile", at = @At("RETURN"))
	private static Stream<PipelineCache.Key> damascium$ours(Stream<PipelineCache.Key> all,
			ShaderManager.PipelineCompilationContext context) {
		return Pipelines.withOurs(all, context);
	}
}
