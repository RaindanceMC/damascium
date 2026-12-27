package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.opengl.GlRenderPass;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.GameDraw;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Supplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Everything that Minecraft draws comes through here, and a pack may want to draw it instead. */
@Mixin(GlCommandEncoder.class)
abstract class GlCommandEncoderMixin {
	@Inject(
			method = "createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/textures/GpuTextureView;Ljava/util/OptionalInt;Lcom/mojang/blaze3d/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/blaze3d/systems/RenderPassBackend;",
			at = @At("HEAD"))
	private void damascium$into(Supplier<String> label, GpuTextureView colors, OptionalInt color, GpuTextureView depths,
			OptionalDouble depth,
			CallbackInfoReturnable<?> ci) {
		GameDraw.into(colors);
	}

	@WrapMethod(method = "drawFromBuffers")
	private void damascium$draw(GlRenderPass pass, int base, int first, int count, VertexFormat.IndexType type, GlRenderPipeline pipeline,
			int instances, Operation<Void> original) {
		if (!Frame.isDrawing() || !GameDraw.draw(pass, base, first, count, type, pipeline, instances)) {
			original.call(pass, base, first, count, type, pipeline, instances);
		}
	}
}
