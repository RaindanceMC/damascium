package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.helpers.Capes;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Tells {@link Capes} how far Minecraft lifts the cape. */
@Mixin(CapeLayer.class)
abstract class CapeLayerMixin {
	@ModifyArg(
			method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I"
					+ "Lnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;", ordinal = 0))
	private float damascium$lift(float degrees, @Local(argsOnly = true) AbstractClientPlayer player,
			@Local(argsOnly = true, ordinal = 2) float partialTick) {
		Capes.lift(degrees, player.tickCount + partialTick);
		return degrees;
	}
}
