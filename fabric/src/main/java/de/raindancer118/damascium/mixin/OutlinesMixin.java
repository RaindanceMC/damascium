package de.raindancer118.damascium.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import de.raindancer118.damascium.engine.Outlines;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Leaves out the layer with the outlines of glowing mobs while there is nothing in it (lemma 27 of docs/PROOF.md). For that,
 * {@link Outlines} has to know when the layer was cleared and who might have drawn into it since.
 */
@Mixin(LevelRenderer.class)
abstract class OutlinesMixin {
	@Shadow
	private RenderTarget entityTarget;

	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;clear(Z)V"))
	private void damascium$clear(RenderTarget target, boolean checkError, Operation<Void> clear) {
		clear.call(target, checkError);
		if (target == entityTarget) {
			Outlines.cleared(target.frameBufferId);
		}
	}

	@Inject(method = "entityTarget", at = @At("HEAD"))
	private void damascium$asked(CallbackInfoReturnable<RenderTarget> result) {
		Outlines.asked();
	}

	@WrapOperation(
			method = "doEntityOutline",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen(IIZ)V"))
	private void damascium$layOver(RenderTarget layer, int width, int height, boolean disableBlend, Operation<Void> draw) {
		if (Outlines.on && Outlines.isEmpty(layer.frameBufferId)) {
			Outlines.leaveOut(width, height);
		} else {
			draw.call(layer, width, height, disableBlend);
		}
	}
}
