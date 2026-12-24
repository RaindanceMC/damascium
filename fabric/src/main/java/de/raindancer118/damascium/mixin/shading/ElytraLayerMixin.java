package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Wings with the picture of a cape on them have a number of their own. */
@Mixin(ElytraLayer.class)
abstract class ElytraLayerMixin {
	private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
			+ "ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V";

	@Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"))
	private void damascium$begin(CallbackInfo ci, @Local(argsOnly = true) LivingEntity entity) {
		boolean caped = entity instanceof AbstractClientPlayer player && player.getSkin().capeTexture() != null
				&& player.isModelPartShown(PlayerModelPart.CAPE);
		Frame.wear(caped ? "minecraft:elytra_with_cape" : "minecraft:elytra");
	}

	@Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
	private void damascium$end(CallbackInfo ci) {
		Frame.noItem();
	}
}
