package de.raindancer118.damascium.duel.mixin;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import de.raindancer118.damascium.duel.Duel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Leaves out water for {@link Duel#isDry}. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.Terrain", remap = false)
abstract class TerrainMixin {
	/** The last one, everything before it is opaque. */
	private static final int TRANSLUCENT = 2;

	@Inject(method = "commands", at = @At("HEAD"), cancellable = true)
	private void duel$commands(int layer, CallbackInfoReturnable<GpuBufferSlice> cir) {
		if (Duel.isDry && layer == TRANSLUCENT) {
			cir.setReturnValue(null);
		}
	}
}
