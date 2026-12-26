package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.engine.EdgeProof;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Looks for terrain nearby that has not ended, see {@link EdgeProof}. */
@Mixin(targets = "de.raindancer118.damascium.engine.NearEdge", remap = false)
abstract class NearEdgeMixin {
	@Unique
	private static final boolean duel$PROOF = System.getProperty("duel.proof") != null;

	@Shadow
	@Final
	private Matrix4f fromScreen;

	@Shadow
	private int width;

	@Shadow
	private int height;

	@Shadow
	private double begin;

	@Shadow
	private double end;

	@Shadow
	private double sea;

	@Shadow
	private boolean isUp;

	@Shadow
	private int step;

	@Shadow
	@Final
	private static float STEP;

	@Unique
	private boolean duel$wasUp;

	@Inject(method = "raise", at = @At("RETURN"))
	private void duel$raised(int sections, int depthTexture, int width, int height, @Coerce Object viewpoint, CallbackInfo ci) {
		if (duel$PROOF && isUp) {
			EdgeProof.raised(sections, depthTexture, viewpoint, sea);
		}
	}

	@Inject(method = "lower", at = @At("HEAD"))
	private void duel$lower(CallbackInfo ci) {
		duel$wasUp = isUp;
	}

	@Inject(method = "lower", at = @At("RETURN"))
	private void duel$lowered(int behind, CallbackInfo ci) {
		if (duel$PROOF && duel$wasUp) {
			EdgeProof.lowered(this, behind, fromScreen, width, height, begin, end, step * STEP);
		}
	}
}
