package de.raindancer118.damascium.mixin.shading;

import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.backend.opengl.GlCommandEncoder;
import com.mojang.renderpearl.backend.opengl.GlRenderPass;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.GameDraw;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Everything that Minecraft draws comes through here, and a pack may want to draw it instead. */
@Mixin(GlCommandEncoder.class)
abstract class GlCommandEncoderMixin {
	@Shadow
	protected abstract void setupDraw(GlRenderPass pass);

	@Inject(method = "createRenderPass", at = @At("HEAD"))
	private void damascium$into(RenderPassDescriptor targets, CallbackInfoReturnable<?> ci) {
		GameDraw.into(targets);
	}

	@Inject(method = "createRenderPass", at = @At("RETURN"))
	private void damascium$in(RenderPassDescriptor targets, CallbackInfoReturnable<?> pass) {
		GameDraw.in((GlRenderPass) pass.getReturnValue());
	}

	@Inject(
			method = "executeDraw",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/renderpearl/backend/opengl/GlCommandEncoder;setupDraw(Lcom/mojang/renderpearl/backend/opengl/GlRenderPass;)V",
					shift = At.Shift.AFTER),
			cancellable = true)
	private void damascium$draw(GlRenderPass pass, int base, int first, int count, IndexType type, int instances, int firstInstance,
			CallbackInfo ci) {
		if (Frame.isDrawing()) {
			if (GameDraw.draw(pass, base, first, count, type, instances)) {
				ci.cancel();
			} else {
				// A pack that breaks in the middle leaves its own things behind
				setupDraw(pass);
			}
		}
	}
}
