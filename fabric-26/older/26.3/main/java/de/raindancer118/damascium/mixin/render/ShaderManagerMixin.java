package de.raindancer118.damascium.mixin.render;

import com.mojang.renderpearl.api.pipeline.ShaderSource;
import de.raindancer118.damascium.engine.Pipelines;
import java.util.List;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Lets {@link Pipelines} see the shaders of the resource packs, and which pipelines did not compile. */
@Mixin(ShaderManager.class)
abstract class ShaderManagerMixin {
	@ModifyArg(
			method = "apply",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/pipeline/PipelineCache;<init>(Lcom/mojang/renderpearl/api/device/GpuDevice;Lcom/mojang/renderpearl/api/pipeline/ShaderSource;)V"))
	private ShaderSource damascium$look(ShaderSource source) {
		Pipelines.look(source);
		return source;
	}

	/** Minecraft only writes into the log which of those it can do without are missing. */
	@ModifyArg(method = "apply", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
	private Object damascium$notice(Object location) {
		Pipelines.gaveUp((Identifier) location);
		return location;
	}
}
