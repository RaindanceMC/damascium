package de.raindancer118.damascium.mixin.effects;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.raindancer118.damascium.Settings;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Items lie on the ground instead of floating above it. In the air they turn over, in water they stay upright and turn like before. */
@Mixin(ItemEntityRenderer.class)
abstract class ItemEntityRendererMixin {
	/** Half as thick as an item, so that it does not flicker with the ground. */
	@Unique
	private static final float damascium$THIN = 0.02F;

	@Unique
	private static boolean damascium$lies(ItemEntity item) {
		return Settings.get().flatItems && !item.isInWater();
	}

	@WrapOperation(
			method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
	private void damascium$down(PoseStack pose, float x, float y, float z, Operation<Void> translate,
			@Local(argsOnly = true) ItemEntity item,
			@Local BakedModel model) {
		if (!damascium$lies(item)) {
			translate.call(pose, x, y, z);
		} else {
			// Blocks stand on their lower side
			float scale = model.getTransforms().getTransform(ItemDisplayContext.GROUND).scale.y();
			translate.call(pose, x, model.isGui3d() ? 0.25F * scale : damascium$THIN + 0.004F * (item.getId() & 7), z);
		}
	}

	@WrapOperation(
			method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V"))
	private void damascium$lieDown(PoseStack pose, Quaternionf spin, Operation<Void> turn, @Local(argsOnly = true) ItemEntity item,
			@Local BakedModel model) {
		if (!damascium$lies(item)) {
			turn.call(pose, spin);
			return;
		}
		turn.call(pose, Axis.YP.rotation(item.bobOffs * 2));
		if (!model.isGui3d()) {
			turn.call(pose,
					Axis.XP.rotationDegrees(item.onGround() ? 90 : 90 + (float) (60 * Math.clamp(item.getDeltaMovement().y, -0.5, 0.5))));
		}
	}
}
