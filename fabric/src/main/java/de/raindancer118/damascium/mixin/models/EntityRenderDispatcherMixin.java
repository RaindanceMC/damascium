package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Changes the size, the strength and the place of the round shadow below an entity. It is drawn after the entity, when the model has said
 * what it should be like.
 */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Inject(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private void damascium$enter(CallbackInfo ci, @Local(argsOnly = true) Entity entity, @Local EntityRenderer<? super Entity> renderer) {
		if (PackModels.active) {
			PackModels.enter(entity, renderer.shadowRadius, renderer.shadowStrength);
		}
	}

	@ModifyExpressionValue(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;getShadowRadius(Lnet/minecraft/world/entity/Entity;)F"))
	private float damascium$size(float usual, @Local EntityRenderer<? super Entity> renderer) {
		return PackModels.shadowSize(usual, renderer.shadowRadius);
	}

	@ModifyExpressionValue(
			method = "render",
			at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;shadowStrength:F"))
	private float damascium$opacity(float usual) {
		return PackModels.shadowOpacity(usual);
	}

	@Inject(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/Entity;FFLnet/minecraft/world/level/LevelReader;F)V"))
	private void damascium$shift(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
		PackModels.shiftShadow(pose, 1);
	}

	@Inject(
			method = "render",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderShadow(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/Entity;FFLnet/minecraft/world/level/LevelReader;F)V",
					shift = At.Shift.AFTER))
	private void damascium$shiftBack(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
		PackModels.shiftShadow(pose, -1);
	}
}
