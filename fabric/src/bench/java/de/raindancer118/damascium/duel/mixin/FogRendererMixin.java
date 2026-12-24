package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Reveal;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No fog in the pictures of {@link Reveal}. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@Inject(method = "setupFog", at = @At("RETURN"))
	private static void duel$noFog(CallbackInfo ci) {
		if (Reveal.bare) {
			FogRenderer.setupNoFog();
		}
	}
}
