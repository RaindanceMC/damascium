package de.raindancer118.damascium.mixin.shading;

import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out the picture of water in front of the eyes if the pack paints its own. */
@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectRendererMixin {
	@Inject(method = "renderWater", at = @At("HEAD"), cancellable = true)
	private static void damascium$hideWater(CallbackInfo ci) {
		if (Frame.hides("underwaterOverlay")) {
			ci.cancel();
		}
	}
}
