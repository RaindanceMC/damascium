package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.ShaderSource;
import de.raindancer118.damascium.engine.Pipelines;
import java.util.List;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Without our pipelines the game goes on, only without our engine. */
@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
	@ModifyArg(
			method = "apply",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/pipeline/PipelineCache;<init>(Lcom/mojang/blaze3d/pipeline/PipelineBuilder;Lcom/mojang/blaze3d/pipeline/ShaderSource;)V"))
	private ShaderSource damascium$look(ShaderSource source) {
		Pipelines.look(source);
		return source;
	}

	@WrapWithCondition(method = "apply", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
	private boolean damascium$isNeeded(List<?> failed, Object location, @Local PipelineCache.Key key) {
		return !Pipelines.gaveUp(key.pipeline().getLocation());
	}
}
