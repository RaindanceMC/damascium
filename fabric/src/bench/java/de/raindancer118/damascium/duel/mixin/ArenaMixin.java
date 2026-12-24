package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Causes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts how often the memory for corners had to grow. */
@Mixin(targets = "de.raindancer118.damascium.engine.Arena", remap = false)
abstract class ArenaMixin {
	@Inject(method = "grow", at = @At("HEAD"))
	private void duel$grows(CallbackInfo ci) {
		Causes.GROWTH.happened();
	}
}
