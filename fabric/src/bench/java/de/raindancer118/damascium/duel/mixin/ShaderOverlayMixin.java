package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.LatePack;
import de.raindancer118.damascium.ui.ShaderOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets the shader pack come later than it would, see {@link LatePack}. */
@Mixin(ShaderOverlay.class)
abstract class ShaderOverlayMixin {
	@Inject(method = "isWorldShown", at = @At("HEAD"), cancellable = true)
	private static void duel$wait(CallbackInfoReturnable<Boolean> result) {
		if (LatePack.isHeldBack()) {
			result.setReturnValue(false);
		}
	}
}
