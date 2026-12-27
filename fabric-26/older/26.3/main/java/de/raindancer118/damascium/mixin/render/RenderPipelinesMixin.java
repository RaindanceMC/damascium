package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import de.raindancer118.damascium.engine.Pipelines;
import java.util.List;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Without our pipelines the game goes on, only without our engine. */
@Mixin(RenderPipelines.class)
abstract class RenderPipelinesMixin {
	@ModifyReturnValue(method = "optionalPipelines", at = @At("RETURN"))
	private static List<RenderPipeline> damascium$ours(List<RenderPipeline> optional) {
		return Pipelines.withOurs(optional);
	}
}
