package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.engine.Proof;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Compares what OpenGL 3.3 draws with the complete picture, too. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.LegacyRenderer")
abstract class LegacyRendererMixin {
	@Unique
	private static final boolean duel$PROOF = System.getProperty("duel.proof") != null;

	@Inject(method = "store", at = @At("HEAD"))
	private void duel$store(@Coerce Object section, @Coerce Object mesh, CallbackInfoReturnable<Boolean> cir) {
		if (duel$PROOF) {
			Proof.stored(section, mesh);
		}
	}

	@Inject(method = "drawOpaque", at = @At("HEAD"))
	private void duel$beforeOpaque(CallbackInfo ci) {
		if (duel$PROOF) {
			Proof.begin(this);
		}
	}

	@Inject(method = "drawOpaque", at = @At("RETURN"))
	private void duel$afterOpaque(@Coerce Object viewpoint, CallbackInfo ci) {
		if (duel$PROOF) {
			Proof.end(this, viewpoint);
		}
	}
}
