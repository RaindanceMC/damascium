package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the pack go on right after Minecraft has moved the model of a mob for what the mob carries, gives the model the texture that the
 * pack wants, and draws what has another one besides.
 */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin<S extends LivingEntityRenderState, M extends EntityModel<? super S>> {
	@Shadow
	protected M model;

	@Shadow
	protected abstract boolean isBodyVisible(S state);

	@Inject(
			method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V",
					shift = At.Shift.AFTER))
	private void damascium$move(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state) {
		if (PackModels.active) {
			PackModels.move(model, state);
		}
	}

	@ModifyExpressionValue(
			method = "getRenderType",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getTextureLocation(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)Lnet/minecraft/resources/Identifier;"))
	private Identifier damascium$texture(Identifier usual, @Local(argsOnly = true) LivingEntityRenderState state) {
		return PackModels.texture(model, state, usual);
	}

	@SuppressWarnings("unchecked")
	@Inject(
			method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V",
					shift = At.Shift.AFTER))
	private void damascium$paint(CallbackInfo ci, @Local(argsOnly = true) LivingEntityRenderState state,
			@Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) SubmitNodeCollector collector) {
		if (PackModels.active) {
			PackModels.paint(model, (S) state, isBodyVisible((S) state), pose, collector);
		}
	}
}
