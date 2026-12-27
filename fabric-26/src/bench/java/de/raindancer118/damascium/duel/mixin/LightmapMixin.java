package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Duel;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The light of blocks flickers even while the time stands still, and then no two pictures are the same. */
@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void duel$hold(CallbackInfo ci) {
		if (Duel.everything != null) {
			ci.cancel();
		}
	}
}
