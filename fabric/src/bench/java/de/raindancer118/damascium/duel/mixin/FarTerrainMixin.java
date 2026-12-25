package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.engine.FarProof;
import de.raindancer118.damascium.engine.FarTerrain;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Compares the far terrain with all of it, see {@link FarProof}. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.FarTerrain")
abstract class FarTerrainMixin {
	@Unique
	private static final boolean duel$PROOF = System.getProperty("duel.proof") != null;

	@Inject(method = "drawVisible", at = @At("HEAD"))
	private void duel$begin(FarTerrain.Programs colored, FarTerrain.Programs ofDepth, Matrix4f view, Matrix4f projection, Vec3 camera,
			int depthTexture, int width,
			int height, boolean isStill, Vector2f shift, CallbackInfo ci) {
		if (duel$PROOF) {
			FarProof.begin(depthTexture, width, height);
		}
	}

	@Inject(method = "drawVisible", at = @At("RETURN"))
	private void duel$check(FarTerrain.Programs colored, FarTerrain.Programs ofDepth, Matrix4f view, Matrix4f projection, Vec3 camera,
			int depthTexture, int width,
			int height, boolean isStill, Vector2f shift, CallbackInfo ci) {
		if (duel$PROOF) {
			FarProof.check(this, colored, view, projection, camera, depthTexture, width, height, isStill);
		}
	}
}
