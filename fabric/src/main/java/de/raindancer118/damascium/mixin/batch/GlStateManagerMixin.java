package de.raindancer118.damascium.mixin.batch;

import com.mojang.blaze3d.platform.GlStateManager;
import de.raindancer118.damascium.batch.Sharp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GlStateManager.class)
abstract class GlStateManagerMixin {
	@Inject(method = "_genTexture", at = @At("RETURN"))
	private static void damascium$created(CallbackInfoReturnable<Integer> result) {
		Sharp.created(result.getReturnValueI());
	}

	@Inject(method = "_genTextures", at = @At("TAIL"))
	private static void damascium$created(int[] textures, CallbackInfo ci) {
		for (int texture : textures) {
			Sharp.created(texture);
		}
	}
}
