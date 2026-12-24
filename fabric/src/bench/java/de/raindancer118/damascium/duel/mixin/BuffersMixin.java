package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.GpuTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** How long the smaller copies of the pictures of a shader pack take. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.shading.Buffers", remap = false)
abstract class BuffersMixin {
	@Inject(method = "makeMipmaps", at = @At("HEAD"))
	private void duel$begin(CallbackInfo ci) {
		GpuTimer.beginPass("mipmaps");
	}

	@Inject(method = "makeMipmaps", at = @At("RETURN"))
	private void duel$end(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
