package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.engine.Rain;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Draws rain and snow without the empty parts of their texture (O9 of docs/proof/older.md). Other mods that change the weather come first.
 */
@Mixin(value = WeatherEffectRenderer.class, priority = 1100)
abstract class WeatherEffectRendererMixin {
	/** What Minecraft draws from. */
	@Unique
	private GpuBuffer damascium$entries;

	@WrapOperation(
			method = "render*",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/vertex/VertexFormat;uploadImmediateVertexBuffer(Ljava/nio/ByteBuffer;)Lcom/mojang/blaze3d/buffers/GpuBuffer;"))
	private GpuBuffer damascium$streaks(VertexFormat format, ByteBuffer curtains, Operation<GpuBuffer> upload,
			@Local(argsOnly = true) WeatherRenderState state) {
		var streaks = Rain.read(curtains, state.rainColumns.size(), state.snowColumns.size());
		damascium$entries = upload.call(format, streaks != null ? streaks : curtains);
		return damascium$entries;
	}

	/** Minecraft draws the snow after the rain, so its first column is the one behind all rain. */
	@WrapOperation(
			method = "render*",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;renderWeather(Lcom/mojang/blaze3d/systems/RenderPass;Lnet/minecraft/client/renderer/texture/AbstractTexture;II)V",
					ordinal = 0))
	private void damascium$rain(WeatherEffectRenderer self, RenderPass pass, AbstractTexture texture, int first, int count,
			Operation<Void> original, @Local RenderPipeline pipeline) {
		if (!Rain.paint(pass, pipeline, damascium$entries, false)) {
			original.call(self, pass, texture, first, count);
		}
	}

	@WrapOperation(
			method = "render*",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;renderWeather(Lcom/mojang/blaze3d/systems/RenderPass;Lnet/minecraft/client/renderer/texture/AbstractTexture;II)V",
					ordinal = 1))
	private void damascium$snow(WeatherEffectRenderer self, RenderPass pass, AbstractTexture texture, int first, int count,
			Operation<Void> original, @Local RenderPipeline pipeline) {
		if (!Rain.paint(pass, pipeline, damascium$entries, true)) {
			original.call(self, pass, texture, first, count);
		}
	}
}
