package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.models.Mushrooms;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.entity.layers.MushroomCowMushroomLayer;
import net.minecraft.client.renderer.entity.state.MushroomCowRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Draws the mushrooms of a mooshroom with the texture that the pack has for them. They are the one part of a mob that is a block, see
 * {@link Mushrooms}.
 */
@Mixin(MushroomCowMushroomLayer.class)
abstract class MushroomCowMushroomLayerMixin {
	@WrapOperation(
			method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/MushroomCowRenderState;FF)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/layers/MushroomCowMushroomLayer;submitMushroomBlock(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IZILnet/minecraft/client/renderer/block/BlockModelRenderState;I)V"))
	private void damascium$grow(MushroomCowMushroomLayer layer, PoseStack pose, SubmitNodeCollector collector, int light, boolean isOutline,
			int outlineColor, BlockModelRenderState usual, int overlay, Operation<Void> original,
			@Local(argsOnly = true) MushroomCowRenderState state) {
		if (Mushrooms.isChanged(state.variant)) {
			Mushrooms.draw(pose, collector, light, isOutline, outlineColor, state.variant, overlay);
		} else {
			original.call(layer, pose, collector, light, isOutline, outlineColor, usual, overlay);
		}
	}
}
