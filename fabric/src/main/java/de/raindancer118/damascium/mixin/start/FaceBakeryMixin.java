package de.raindancer118.damascium.mixin.start;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Gives every bake its own texture coordinates. Minecraft shrinks those of the face itself and puts them back afterwards. Models with the
 * same parent have the same face, so with several threads they would see each other's changes.
 */
@Mixin(FaceBakery.class)
abstract class FaceBakeryMixin {
	@ModifyExpressionValue(
			method = "bakeQuad",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/block/model/BlockElementFace;uv()Lnet/minecraft/client/renderer/block/model/BlockFaceUV;"))
	private BlockFaceUV damascium$ofItsOwn(BlockFaceUV face) {
		return new BlockFaceUV(face.uvs.clone(), face.rotation);
	}
}
