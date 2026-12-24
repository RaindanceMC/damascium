package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A cape is no item, but packs can give it a number like one. */
@Mixin(CapeLayer.class)
abstract class CapeLayerMixin {
	private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
			+ "ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V";

	@Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"))
	private void damascium$begin(CallbackInfo ci) {
		Frame.wear("minecraft:player_cape");
	}

	@Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
	private void damascium$end(CallbackInfo ci) {
		Frame.noItem();
	}
}
