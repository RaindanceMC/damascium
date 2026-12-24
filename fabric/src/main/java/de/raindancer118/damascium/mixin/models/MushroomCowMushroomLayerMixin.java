package de.raindancer118.damascium.mixin.models;

import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.models.Mushrooms;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.MushroomCowMushroomLayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the mushrooms of a mooshroom with the texture that the pack has for them. They are the one part of a mob that is a block, see
 * {@link Mushrooms}.
 */
@Mixin(MushroomCowMushroomLayer.class)
abstract class MushroomCowMushroomLayerMixin {
	@Inject(method = "renderMushroomBlock", at = @At("HEAD"), cancellable = true)
	private void damascium$grow(PoseStack pose, MultiBufferSource buffers, int light, boolean isOutline, BlockState mushroom, int overlay,
			BakedModel usual, CallbackInfo ci) {
		if (Mushrooms.isChanged(mushroom)) {
			Mushrooms.draw(pose, buffers, light, isOutline, mushroom, overlay);
			ci.cancel();
		}
	}
}
