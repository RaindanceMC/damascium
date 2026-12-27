package de.raindancer118.damascium.duel.mixin;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import de.raindancer118.damascium.duel.DrawnQuads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link DrawnQuads} where the graphics card counts them. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.Visibility", remap = false)
abstract class VisibilityMixin {
	@Shadow
	abstract GpuBuffer counts();

	@Inject(method = "test", at = @At("TAIL"))
	private void duel$test(CallbackInfo ci) {
		DrawnQuads.find(counts());
	}
}
