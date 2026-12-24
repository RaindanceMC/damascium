package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.entity.layers.HorseArmorLayer;
import net.minecraft.world.entity.animal.horse.Horse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The armor of horses counts as the item that it is. */
@Mixin(HorseArmorLayer.class)
abstract class HorseArmorLayerMixin {
	private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
			+ "ILnet/minecraft/world/entity/animal/horse/Horse;FFFFFF)V";

	@Inject(method = RENDER, at = @At("HEAD"))
	private void damascium$begin(CallbackInfo ci, @Local(argsOnly = true) Horse horse) {
		Frame.armor(horse.getBodyArmorItem());
	}

	@Inject(method = RENDER, at = @At("RETURN"))
	private void damascium$end(CallbackInfo ci) {
		Frame.noItem();
	}
}
