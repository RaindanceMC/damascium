package de.raindancer118.damascium.mixin.preview;

import de.raindancer118.damascium.preview.Preview;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Distant Horizons takes the preview for the world and draws the hills of that into it. Versions without these methods are noticed by
 * {@link Preview#isPossible}.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.ClientApi", remap = false)
abstract class DistantHorizonsMixin {
	@Inject(method = {"renderLodLayer", "renderFadePass"}, at = @At("HEAD"), cancellable = true, require = 0)
	private void damascium$onlyInWorld(CallbackInfo ci) {
		if (Preview.keepsHillsOut()) {
			ci.cancel();
		}
	}
}
