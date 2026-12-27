package de.raindancer118.damascium.mixin.shading;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import de.raindancer118.damascium.shading.ScreenQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack that somebody else bound a framebuffer, or it would think that its own is still there. */
@Mixin(value = GlStateManager.class, remap = false)
abstract class GlStateManagerMixin {
	@Inject(method = "_glBindFramebuffer", at = @At("HEAD"))
	private void damascium$bound(int target, int framebuffer, CallbackInfo ci) {
		ScreenQuad.forgetBinding();
	}
}
