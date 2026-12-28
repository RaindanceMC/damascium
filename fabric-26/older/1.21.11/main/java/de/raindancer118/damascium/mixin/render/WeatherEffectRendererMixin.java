package de.raindancer118.damascium.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.engine.Rain;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Draws rain and snow without the empty parts of their texture (O9 of docs/proof/older.md). Minecraft writes them among everything else
 * that is translucent here, so ours get a pass of their own in the same place. Other mods that change the weather come first.
 */
@Mixin(value = WeatherEffectRenderer.class, priority = 1100)
abstract class WeatherEffectRendererMixin {
	@Unique
	private static final int damascium$COLUMN_BYTES = 4 * DefaultVertexFormat.PARTICLE.getVertexSize();
	/** For what Minecraft writes, null before the first rain. */
	@Unique
	private ByteBufferBuilder damascium$curtains;

	@WrapOperation(
			method = "render*",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;renderInstances(Lcom/mojang/blaze3d/vertex/VertexConsumer;Ljava/util/List;Lnet/minecraft/world/phys/Vec3;FIF)V",
					ordinal = 0))
	private void damascium$rain(WeatherEffectRenderer self, VertexConsumer usual, List<?> columns, Vec3 camera, float alpha, int radius,
			float intensity, Operation<Void> original) {
		if (!damascium$draw(self, columns, camera, alpha, radius, intensity, original, false)) {
			original.call(self, usual, columns, camera, alpha, radius, intensity);
		}
	}

	@WrapOperation(
			method = "render*",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;renderInstances(Lcom/mojang/blaze3d/vertex/VertexConsumer;Ljava/util/List;Lnet/minecraft/world/phys/Vec3;FIF)V",
					ordinal = 1))
	private void damascium$snow(WeatherEffectRenderer self, VertexConsumer usual, List<?> columns, Vec3 camera, float alpha, int radius,
			float intensity, Operation<Void> original) {
		if (!damascium$draw(self, columns, camera, alpha, radius, intensity, original, true)) {
			original.call(self, usual, columns, camera, alpha, radius, intensity);
		}
	}

	/** @return false if Minecraft has to do it */
	@Unique
	private boolean damascium$draw(WeatherEffectRenderer self, List<?> columns, Vec3 camera, float alpha, int radius, float intensity,
			Operation<Void> original, boolean isSnow) {
		if (!Rain.isOurs()) {
			return false;
		}
		if (damascium$curtains == null) {
			damascium$curtains = new ByteBufferBuilder(columns.size() * damascium$COLUMN_BYTES);
		}
		var builder = new BufferBuilder(damascium$curtains, VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
		original.call(self, builder, columns, camera, alpha, radius, intensity);
		try (var mesh = builder.buildOrThrow()) {
			var streaks = Rain.read(mesh.vertexBuffer(), isSnow ? 0 : columns.size(), isSnow ? columns.size() : 0);
			if (streaks == null) {
				return false;
			}
			var entries = DefaultVertexFormat.PARTICLE.uploadImmediateVertexBuffer(streaks);
			var target = OutputTarget.WEATHER_TARGET.getRenderTarget();
			try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Weather Effect",
					target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
				return Rain.paint(pass, Minecraft.useShaderTransparency() ? RenderPipelines.WEATHER_DEPTH_WRITE
						: RenderPipelines.WEATHER_NO_DEPTH_WRITE, entries, isSnow);
			}
		}
	}
}
