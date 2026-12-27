package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlCommandEncoder;
import com.mojang.renderpearl.backend.opengl.GlRenderPass;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.GameDraw;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Everything that Minecraft draws comes through here, and a pack may want to draw it instead. */
@Mixin(GlCommandEncoder.class)
abstract class GlCommandEncoderMixin {
	@Inject(method = "createRenderPass", at = @At("HEAD"))
	private void damascium$into(RenderPassDescriptor targets, CallbackInfoReturnable<?> ci) {
		GameDraw.into(targets);
	}

	@Inject(method = "applyPipelineState", at = @At("RETURN"))
	private void damascium$setUp(RenderPipeline pipeline, CallbackInfo ci) {
		GameDraw.setUp(pipeline);
	}

	@WrapMethod(method = "drawFromBuffers")
	private void damascium$draw(GlRenderPass pass, int base, int first, int count, IndexType type, GlRenderPipeline pipeline, int instances,
			int firstInstance, Operation<Void> original) {
		if (!Frame.isDrawing() || !GameDraw.draw(pass, base, first, count, type, pipeline, instances)) {
			original.call(pass, base, first, count, type, pipeline, instances, firstInstance);
		}
	}
}
