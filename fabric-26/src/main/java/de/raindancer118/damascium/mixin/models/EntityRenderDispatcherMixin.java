package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.models.PackModels;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves the round shadow below an entity to where the pack wants it. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Inject(
			method = "submit",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitShadow(Lcom/mojang/blaze3d/vertex/PoseStack;FLjava/util/List;)V"))
	private void damascium$shift(CallbackInfo ci, @Local(argsOnly = true) EntityRenderState state, @Local(argsOnly = true) PoseStack pose) {
		PackModels.shiftShadow(state, pose, 1);
	}

	@Inject(
			method = "submit",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitShadow(Lcom/mojang/blaze3d/vertex/PoseStack;FLjava/util/List;)V",
					shift = At.Shift.AFTER))
	private void damascium$shiftBack(CallbackInfo ci, @Local(argsOnly = true) EntityRenderState state,
			@Local(argsOnly = true) PoseStack pose) {
		PackModels.shiftShadow(state, pose, -1);
	}
}
