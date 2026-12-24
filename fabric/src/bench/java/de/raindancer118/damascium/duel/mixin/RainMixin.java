package de.raindancer118.damascium.duel.mixin;

import com.mojang.blaze3d.vertex.MeshData;
import de.raindancer118.damascium.engine.Rain;
import de.raindancer118.damascium.engine.RainProof;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets {@link RainProof} see the rain before Minecraft draws it once more. */
@Mixin(value = Rain.class, remap = false)
abstract class RainMixin {
	@Inject(method = "draw(Lcom/mojang/blaze3d/vertex/MeshData;)Z", at = @At("HEAD"))
	private static void duel$begin(MeshData mesh, CallbackInfoReturnable<Boolean> result) {
		if (RainProof.WANTED) {
			RainProof.begin();
		}
	}

	@Inject(method = "draw(Lcom/mojang/blaze3d/vertex/MeshData;)Z", at = @At("RETURN"), cancellable = true)
	private static void duel$drawn(MeshData mesh, CallbackInfoReturnable<Boolean> result) {
		if (RainProof.WANTED) {
			RainProof.moveBack();
			if (result.getReturnValueZ()) {
				RainProof.drawn();
				result.setReturnValue(false);
			}
		}
	}
}
