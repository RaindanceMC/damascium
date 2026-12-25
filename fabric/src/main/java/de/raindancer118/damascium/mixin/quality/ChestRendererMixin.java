package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.helpers.Lids;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** For ender chests as well. Closed ones look the same as ever, so {@code StaticBlockEntities} may go on repeating them. */
@Mixin(ChestRenderer.class)
abstract class ChestRendererMixin {
	@ModifyExpressionValue(
			method = "render(Lnet/minecraft/world/level/block/entity/BlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/floats/Float2FloatFunction;get(F)F", remap = false))
	private float damascium$lid(float open) {
		return Lids.ofChest(open);
	}
}
