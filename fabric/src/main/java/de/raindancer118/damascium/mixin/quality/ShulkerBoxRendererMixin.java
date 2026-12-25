package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.helpers.Lids;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only the picture: what stands on the lid is still pushed by Minecraft. */
@Mixin(ShulkerBoxRenderer.class)
abstract class ShulkerBoxRendererMixin {
	@ModifyExpressionValue(
			method = "render(Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/entity/ShulkerBoxBlockEntity;getProgress(F)F"))
	private float damascium$lid(float open) {
		return Lids.of(open);
	}
}
