package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Causes;
import de.raindancer118.damascium.duel.Reveal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "de.raindancer118.damascium.engine.Landscape", remap = false)
abstract class LandscapeMixin {
	@Inject(method = {"update", "list"}, at = @At("HEAD"), cancellable = true)
	private void duel$freeze(CallbackInfo ci) {
		if (Reveal.frozen) {
			ci.cancel();
		}
	}

	@Inject(method = "list", at = @At("HEAD"))
	private void duel$lists(CallbackInfo ci) {
		Causes.LIST.happened();
	}

	@Inject(method = "use", at = @At("HEAD"))
	private void duel$searched(CallbackInfo ci) {
		Causes.SEARCH.happened();
	}
}
