package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.duel.Causes;
import de.raindancer118.damascium.duel.GpuTimer;
import de.raindancer118.damascium.duel.Reveal;
import de.raindancer118.damascium.engine.Proof;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Splits up the first terrain pass, in which Damascium does nearly everything. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.ComputeRenderer")
abstract class GpuMixin {
	@Unique
	private static final boolean PROOF = System.getProperty("duel.proof") != null;
	@Unique
	private static final boolean MESHES = Boolean.getBoolean("duel.meshes");
	@Shadow
	private boolean tested;

	@Inject(method = "store", at = @At("HEAD"))
	private void duel$store(@Coerce Object section, @Coerce Object mesh, CallbackInfoReturnable<Boolean> cir) {
		Causes.STORE.happened();
		if (PROOF) {
			Proof.stored(section, mesh);
		}
		if (MESHES) {
			Proof.built(section, mesh);
		}
	}

	@Inject(method = "drawOpaque", at = @At("HEAD"))
	private void duel$beforeOpaque(CallbackInfo ci) {
		if (Reveal.frozen) {
			Proof.set(this, "sameView", true);
			Proof.set(this, "changed", false);
			tested = true;
		}
		if (PROOF) {
			Proof.begin(this);
		}
	}

	@Inject(method = "drawOpaque", at = @At("RETURN"))
	private void duel$afterOpaque(Matrix4f view, Matrix4f projection, Vec3 camera, CallbackInfo ci) {
		if (Boolean.getBoolean("duel.numbers")) {
			Proof.numbers(this);
		}
		if (PROOF) {
			Proof.end(this, view, projection, camera);
		}
	}

	@Inject(
			method = "drawBlended(Lnet/minecraft/client/renderer/RenderType;ILorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/world/phys/Vec3;)V",
			at = @At("RETURN"))
	private void duel$afterBlended(RenderType type, int layer, Matrix4f view, Matrix4f projection, Vec3 camera, CallbackInfo ci) {
		if (PROOF && type == RenderType.translucent()) {
			Proof.endBlended(this, view, projection, camera);
		}
	}

	@Inject(method = "cullOpaque", at = @At("HEAD"))
	private void duel$cull(CallbackInfo ci) {
		GpuTimer.beginPass("cull");
	}

	@Inject(method = "cullBlended", at = @At("HEAD"))
	private void duel$cullBlended(CallbackInfo ci) {
		GpuTimer.beginPass("cull blended");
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
	@Inject(method = "drawLayer", at = @At("HEAD"))
	private void duel$step(int layer, long offset, int draws, CallbackInfo ci) {
		if (Boolean.getBoolean("duel.count")) {
			GpuTimer.beginPass("draw layer " + layer + ", " + draws + " draws");
		}
	}

	@Inject(method = "drawLayer", at = @At("RETURN"))
	private void duel$stepDone(CallbackInfo ci) {
		if (Boolean.getBoolean("duel.count")) {
			GpuTimer.endPass();
		}
	}

	@Inject(method = "drawShadow", at = @At("HEAD"))
	private void duel$shadow(int layer, Matrix4f view, Matrix4f projection, Vec3 camera, Matrix4f picture, CallbackInfo ci) {
		GpuTimer.beginPass("shadow layer " + layer);
	}

	@Inject(method = "drawShadow", at = @At("RETURN"))
	private void duel$shadowed(int layer, Matrix4f view, Matrix4f projection, Vec3 camera, Matrix4f picture, CallbackInfo ci) {
		if (Proof.SHADOW) {
			Proof.shadow(this, layer, view, projection, camera);
		}
	}

	/** Lemma 7 is another question. */
	@ModifyExpressionValue(
			method = "cullShadow",
			at = @At(
					value = "INVOKE",
					target = "Lde/raindancer118/damascium/engine/ShadowVolume;planes(Lorg/joml/Matrix4f;Lorg/joml/Vector3f;)[Lorg/joml/Vector4f;"))
	private Vector4f[] duel$wholeMap(Vector4f[] planes) {
		return Proof.SHADOW ? new Vector4f[0] : planes;
	}

	@Inject(method = "buildPyramid", at = @At("HEAD"))
	private void duel$pyramid(CallbackInfo ci) {
		GpuTimer.beginPass("pyramid");
	}

	@Inject(
			method = {"cullOpaque", "cullBlended", "pick", "drawKnown", "drawNew", "drawInView", "drawShadow", "buildPyramid"},
			at = @At("RETURN"))
	private void duel$done(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
