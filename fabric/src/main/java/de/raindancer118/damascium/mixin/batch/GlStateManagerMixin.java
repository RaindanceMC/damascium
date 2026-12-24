package de.raindancer118.damascium.mixin.batch;

import com.mojang.blaze3d.platform.GlStateManager;
import de.raindancer118.damascium.batch.CutoutTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells {@link CutoutTextures} which textures are new. */
@Mixin(GlStateManager.class)
abstract class GlStateManagerMixin {
	@Inject(method = "_genTexture", at = @At("RETURN"))
	private static void damascium$created(CallbackInfoReturnable<Integer> result) {
		CutoutTextures.created(result.getReturnValueI());
	}

	@Inject(method = "_genTextures", at = @At("TAIL"))
	private static void damascium$created(int[] textures, CallbackInfo ci) {
		for (int texture : textures) {
			CutoutTextures.created(texture);
		}
	}
}
