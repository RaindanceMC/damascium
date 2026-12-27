package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.pipeline.RenderTarget;
import de.raindancer118.damascium.shading.Renewed;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Another GUI scale or a mod that wants a stencil make the textures anew, often with the same size and the same numbers. */
@Mixin(RenderTarget.class)
abstract class RenderTargetMixin implements Renewed {
	@Unique
	private static int damascium$made;
	/** The one for the window makes its first textures without {@code createBuffers}. */
	@Unique
	private int damascium$textures = ++damascium$made;

	@Inject(method = "createBuffers", at = @At("HEAD"))
	private void damascium$renew(int width, int height, CallbackInfo ci) {
		damascium$textures = ++damascium$made;
	}

	@Override
	public int damascium$textures() {
		return damascium$textures;
	}
}
