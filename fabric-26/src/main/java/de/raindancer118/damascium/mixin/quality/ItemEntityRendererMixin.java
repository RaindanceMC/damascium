package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.raindancer118.damascium.helpers.LyingItems;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces floating and turning by {@link LyingItems}. */
@Mixin(ItemEntityRenderer.class)
abstract class ItemEntityRendererMixin {
	private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;"
			+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
			+ "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	@Inject(
			method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
			at = @At("RETURN"))
	private void damascium$prepare(ItemEntity item, ItemEntityRenderState state, float partialTick, CallbackInfo ci) {
		LyingItems.prepare(item, state);
	}

	@WrapOperation(method = SUBMIT, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
	private void damascium$layDown(PoseStack pose, float x, float y, float z, Operation<Void> original,
			@Local(argsOnly = true) ItemEntityRenderState state, @Local AABB shape) {
		if (((LyingItems.Lying) state).damascium$lies()) {
			LyingItems.place(pose, state, shape);
		} else {
			original.call(pose, x, y, z);
		}
	}

	@WrapOperation(
			method = SUBMIT,
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotate(Lcom/mojang/math/Axis;F)V"))
	private void damascium$keepStill(PoseStack pose, Axis axis, float turn, Operation<Void> original,
			@Local(argsOnly = true) ItemEntityRenderState state) {
		if (!((LyingItems.Lying) state).damascium$lies()) {
			original.call(pose, axis, turn);
		}
	}
}
