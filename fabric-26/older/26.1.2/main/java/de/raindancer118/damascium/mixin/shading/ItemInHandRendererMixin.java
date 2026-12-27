package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.HandPass;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws what is solid in the hands apart from what is translucent, with a pack each has its own place in the picture. */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
	@Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
	private void damascium$oneHalf(CallbackInfo ci, @Local(argsOnly = true) ItemStack stack) {
		if (Frame.skipsHand(stack)) {
			ci.cancel();
		}
	}

	/** What else is waiting has not had its turn yet. */
	@ModifyExpressionValue(
			method = "renderHandsWithItems",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/GameRenderer;getFeatureRenderDispatcher()Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;"))
	private FeatureRenderDispatcher damascium$onlyHands(FeatureRenderDispatcher own) {
		return HandPass.dispatcher(own);
	}
}
