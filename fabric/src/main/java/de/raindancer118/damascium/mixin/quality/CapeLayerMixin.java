package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.helpers.Capes;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Capes} whose cape comes next. */
@Mixin(CapeLayer.class)
abstract class CapeLayerMixin {
	@Inject(
			method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I"
					+ "Lnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"))
	private void damascium$wear(CallbackInfo ci, @Local(argsOnly = true) AbstractClientPlayer player,
			@Local(argsOnly = true, ordinal = 2) float partialTick) {
		Capes.wear(player, partialTick);
	}
}
