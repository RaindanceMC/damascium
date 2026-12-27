package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws what is solid in the hands apart from what is translucent, with a pack each has its own place in the picture. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HandsMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void damascium$oneHalf(CallbackInfo ci, @Local(argsOnly = true) ItemStack stack) {
		if (Frame.skipsHand(stack)) {
			ci.cancel();
		}
	}
}
