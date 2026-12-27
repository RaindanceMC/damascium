package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.DrawnQuads;
import de.raindancer118.damascium.duel.Duel;
import de.raindancer118.damascium.engine.FarTerrain;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Far away {@link Duel#everything} means every side of every tile, even behind the camera. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.FarDraws", remap = false)
abstract class FarDrawsMixin {
	/** So small that every place is in view. */
	private static final Matrix4f ALL_AROUND = new Matrix4f().scaling(1e-9F);

	@Shadow
	@Final
	private FrustumIntersection frustum;
	@Shadow
	private boolean isWhole;

	@Inject(method = "begin", at = @At("TAIL"))
	private void duel$begin(CallbackInfo ci) {
		if (Duel.wantsEverything()) {
			frustum.set(ALL_AROUND, false);
			isWhole = true;
		}
	}

	@Inject(method = "add(Lde/raindancer118/damascium/engine/FarTerrain$Mesh;II)V", at = @At("HEAD"))
	private void duel$count(FarTerrain.Mesh mesh, int begin, int end, CallbackInfo ci) {
		DrawnQuads.addFar(end - begin);
	}

	@Inject(method = "end", at = @At("TAIL"))
	private void duel$end(CallbackInfo ci) {
		DrawnQuads.endFar();
	}
}
