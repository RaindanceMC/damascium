package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Parts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** How long it takes to put finished meshes on the graphics card. */
@Mixin(targets = "de.raindancer118.damascium.engine.BuildJobs", remap = false)
abstract class BuildJobsMixin {
	@Inject(method = "takeOver", at = @At("HEAD"))
	private void duel$uploads(CallbackInfo ci) {
		Parts.UPLOAD.begin();
	}

	@Inject(method = "takeOver", at = @At("RETURN"))
	private void duel$uploaded(CallbackInfo ci) {
		Parts.UPLOAD.end();
	}
}
