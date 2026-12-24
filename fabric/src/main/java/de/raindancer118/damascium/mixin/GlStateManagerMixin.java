package de.raindancer118.damascium.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import de.raindancer118.damascium.engine.Outlines;
import de.raindancer118.damascium.engine.DrawTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the engine which framebuffer is bound. Every part of Minecraft binds them through this one method. */
@Mixin(value = GlStateManager.class, remap = false)
abstract class GlStateManagerMixin {
	@Inject(method = "_glBindFramebuffer", at = @At("HEAD"))
	private static void damascium$bound(int target, int framebuffer, CallbackInfo ci) {
		DrawTarget.bound(target, framebuffer);
		Outlines.bound(framebuffer);
	}
}
