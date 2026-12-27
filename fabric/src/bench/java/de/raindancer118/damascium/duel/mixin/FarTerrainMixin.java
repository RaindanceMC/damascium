package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.GpuTimer;
import de.raindancer118.damascium.engine.FarProof;
import de.raindancer118.damascium.engine.FarTerrain;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Splits up the far terrain into its passes, and compares it with all of it, see {@link FarProof}. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.FarTerrain")
abstract class FarTerrainMixin {
	@Unique
	private static final boolean duel$PROOF = System.getProperty("duel.proof") != null;
	/** What draws everything at once. */
	@Unique
	private static FarTerrain.Programs duel$faces;

	@Inject(method = "drawVisible", at = @At("HEAD"))
	private void duel$begin(FarTerrain.Ways ways, Matrix4f view, Matrix4f projection, Vec3 camera, int depthTexture, int width, int height,
			boolean isStill, Vector2f shift, CallbackInfo ci) {
		duel$faces = ways.ofFaces();
		if (duel$PROOF) {
			FarProof.begin(depthTexture, width, height);
		}
	}

	@Inject(method = "drawVisible", at = @At("RETURN"))
	private void duel$check(FarTerrain.Ways ways, Matrix4f view, Matrix4f projection, Vec3 camera, int depthTexture, int width, int height,
			boolean isStill, Vector2f shift, CallbackInfo ci) {
		if (duel$PROOF) {
			FarProof.check(this, ways.ofFaces(), view, projection, camera, depthTexture, width, height, isStill);
		}
	}

	/** What it draws after the depth. */
	@Inject(method = "drawFaster", at = @At("HEAD"))
	private void duel$colors(CallbackInfo ci) {
		GpuTimer.beginPass("far colors");
	}

	@Inject(method = "findVisible", at = @At("HEAD"))
	private void duel$find(FarTerrain.Programs with, @Coerce Object picture, int depthTexture, CallbackInfo ci) {
		GpuTimer.beginPass(with == duel$faces ? "far terrain" : "far depth");
	}

	@Inject(method = "cull", at = @At("HEAD"))
	private void duel$cull(CallbackInfo ci) {
		GpuTimer.beginPass("far cull");
	}

	@Inject(method = "drawAll(Ljava/util/function/IntSupplier;Lde/raindancer118/damascium/engine/Viewpoint;FF)V", at = @At("HEAD"))
	private void duel$all(CallbackInfo ci) {
		GpuTimer.beginPass("far water");
	}

	@Inject(
			method = {"drawFaster", "findVisible", "cull",
				"drawAll(Ljava/util/function/IntSupplier;Lde/raindancer118/damascium/engine/Viewpoint;FF)V"},
			at = @At("RETURN"))
	private void duel$done(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
