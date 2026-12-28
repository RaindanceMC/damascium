package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import de.raindancer118.damascium.engine.Rain;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Draws rain and snow without the empty parts of their texture (O9 of docs/proof/older.md). Other mods that change the weather come first.
 */
@Mixin(value = WeatherEffectRenderer.class, priority = 1100)
abstract class WeatherEffectRendererMixin {
	@Shadow
	private GpuBuffer vertexBuffer;

	@WrapOperation(
			method = "prepare",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;uploadVertexBuffer(Ljava/nio/ByteBuffer;)V"))
	private void damascium$streaks(WeatherEffectRenderer self, ByteBuffer curtains, Operation<Void> upload,
			@Local(argsOnly = true) WeatherRenderState state) {
		var streaks = Rain.read(curtains, state.rainColumns.size(), state.snowColumns.size());
		upload.call(self, streaks != null ? streaks : curtains);
	}

	/** Minecraft draws the snow after the rain, so its first column is the one behind all rain. */
	@WrapOperation(
			method = "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;renderWeather(Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/texture/AbstractTexture;II)V",
					ordinal = 0))
	private void damascium$rain(WeatherEffectRenderer self, RenderPass pass, AbstractTexture texture, int first, int count,
			Operation<Void> original, @Local(argsOnly = true) RenderPipeline pipeline) {
		if (!Rain.paint(pass, pipeline, vertexBuffer, false)) {
			original.call(self, pass, texture, first, count);
		}
	}

	@WrapOperation(
			method = "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;renderWeather(Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/texture/AbstractTexture;II)V",
					ordinal = 1))
	private void damascium$snow(WeatherEffectRenderer self, RenderPass pass, AbstractTexture texture, int first, int count,
			Operation<Void> original, @Local(argsOnly = true) RenderPipeline pipeline) {
		if (!Rain.paint(pass, pipeline, vertexBuffer, true)) {
			original.call(self, pass, texture, first, count);
		}
	}
}
