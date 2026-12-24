package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the pack go on right after Minecraft has moved clothes that are a model of their own, like those of a drowned or a stray, and gives
 * them the texture that the pack wants.
 */
@Mixin(RenderLayer.class)
abstract class RenderLayerMixin {
	@ModifyReceiver(
			method = "coloredCutoutModelCopyLayerRender",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
	private static EntityModel<?> damascium$note(EntityModel<?> model, Entity entity, float limbSwing, float limbSpeed, float age,
			float headYaw, float headPitch) {
		PackModels.note(model, entity, limbSwing, limbSpeed, age, headYaw, headPitch);
		return model;
	}

	@Inject(
			method = "coloredCutoutModelCopyLayerRender",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V",
					shift = At.Shift.AFTER))
	private static void damascium$move(CallbackInfo ci) {
		PackModels.moveNoted();
	}

	@ModifyArg(
			method = "coloredCutoutModelCopyLayerRender",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;renderColoredCutoutModel(Lnet/minecraft/client/model/EntityModel;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;I)V"))
	private static ResourceLocation damascium$texture(ResourceLocation usual, @Local(argsOnly = true, ordinal = 1) EntityModel<?> model) {
		return PackModels.texture(model, usual);
	}
}
