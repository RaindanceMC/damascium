package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.helpers.LyingItems;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.item.ItemEntity;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Replaces floating and turning by {@link LyingItems}. */
@Mixin(ItemEntityRenderer.class)
abstract class ItemEntityRendererMixin {
	private static final String RENDER = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
			+ "Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
	private void damascium$layDown(PoseStack pose, float x, float y, float z, Operation<Void> original,
			@Local(argsOnly = true) ItemEntity item, @Local BakedModel model) {
		if (LyingItems.lies(item)) {
			LyingItems.place(pose, item, model);
		} else {
			original.call(pose, x, y, z);
		}
	}

	@WrapOperation(
			method = RENDER,
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V"))
	private void damascium$keepStill(PoseStack pose, Quaternionf turn, Operation<Void> original,
			@Local(argsOnly = true) ItemEntity item) {
		if (!LyingItems.lies(item)) {
			original.call(pose, turn);
		}
	}
}
