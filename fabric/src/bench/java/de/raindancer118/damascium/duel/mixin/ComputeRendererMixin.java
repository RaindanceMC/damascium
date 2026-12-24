package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Causes;
import de.raindancer118.damascium.duel.GpuTimer;
import de.raindancer118.damascium.duel.Reveal;
import de.raindancer118.damascium.engine.CullingNumbers;
import de.raindancer118.damascium.engine.MeshPrints;
import de.raindancer118.damascium.engine.Proof;
import de.raindancer118.damascium.engine.ShadowProof;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Splits up the first terrain pass, in which Damascium does nearly everything. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.ComputeRenderer")
abstract class ComputeRendererMixin {
	@Unique
	private static final boolean duel$PROOF = System.getProperty("duel.proof") != null;
	@Unique
	private static final boolean duel$MESHES = Boolean.getBoolean("duel.meshes");
	@Unique
	private static final boolean duel$COUNT = Boolean.getBoolean("duel.count");

	@Inject(method = "store", at = @At("HEAD"))
	private void duel$store(@Coerce Object section, @Coerce Object mesh, CallbackInfoReturnable<Boolean> cir) {
		Causes.STORE.happened();
		if (duel$PROOF) {
			Proof.stored(section, mesh);
		}
		if (duel$MESHES) {
			MeshPrints.add(section, mesh);
		}
	}

	@Inject(method = "drawOpaque", at = @At("HEAD"))
	private void duel$beforeOpaque(CallbackInfo ci) {
		if (Reveal.frozen) {
			Proof.freeze(this);
		}
		if (duel$PROOF) {
			Proof.begin(this);
		}
	}

	@Inject(method = "drawOpaque", at = @At("RETURN"))
	private void duel$afterOpaque(@Coerce Object viewpoint, CallbackInfo ci) {
		if (CullingNumbers.ARE_WANTED) {
			CullingNumbers.frame(this);
		}
		if (duel$PROOF) {
			Proof.end(this, viewpoint);
		}
	}

	@Inject(method = "drawTranslucent", at = @At("RETURN"))
	private void duel$afterTranslucent(RenderType type, int layer, @Coerce Object viewpoint, CallbackInfo ci) {
		if (duel$PROOF && type == RenderType.translucent()) {
			Proof.endTranslucent(this, viewpoint);
		}
	}

	@Inject(method = "cullOpaque", at = @At("HEAD"))
	private void duel$cull(CallbackInfo ci) {
		GpuTimer.beginPass("cull");
	}

	@Inject(method = "cullTranslucent", at = @At("HEAD"))
	private void duel$cullTranslucent(CallbackInfo ci) {
		GpuTimer.beginPass("cull translucent");
	}

	@Inject(method = "pick", at = @At("HEAD"))
	private void duel$pick(CallbackInfo ci) {
		GpuTimer.beginPass("pick");
	}

	@Inject(method = "drawKnown", at = @At("HEAD"))
	private void duel$draw(CallbackInfo ci) {
		GpuTimer.beginPass("draw");
	}

	@Inject(method = "drawNew", at = @At("HEAD"))
	private void duel$drawNew(CallbackInfo ci) {
		GpuTimer.beginPass("draw new");
	}

	/** Too fine for the clock, the queries themselves would cost more than the passes. */
	@Inject(method = "drawIndirect", at = @At("HEAD"))
	private static void duel$step(long offset, int draws, CallbackInfo ci) {
		if (duel$COUNT) {
			GpuTimer.beginPass(draws + " draws");
		}
	}

	@Inject(method = "drawIndirect", at = @At("RETURN"))
	private static void duel$stepDone(CallbackInfo ci) {
		if (duel$COUNT) {
			GpuTimer.endPass();
		}
	}

	@Inject(method = "drawShadow", at = @At("HEAD"))
	private void duel$shadow(int layer, @Coerce Object light, Matrix4f picture, CallbackInfo ci) {
		GpuTimer.beginPass("shadow layer " + layer);
	}

	@Inject(method = "drawShadow", at = @At("RETURN"))
	private void duel$shadowed(int layer, @Coerce Object light, Matrix4f picture, CallbackInfo ci) {
		if (ShadowProof.IS_WANTED) {
			ShadowProof.check(this, layer, light);
		}
	}

	@Inject(method = "buildPyramid", at = @At("HEAD"))
	private void duel$pyramid(CallbackInfo ci) {
		GpuTimer.beginPass("pyramid");
	}

	@Inject(
			method = {"cullOpaque", "cullTranslucent", "pick", "drawKnown", "drawNew", "drawShadow", "buildPyramid"},
			at = @At("RETURN"))
	private void duel$done(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
