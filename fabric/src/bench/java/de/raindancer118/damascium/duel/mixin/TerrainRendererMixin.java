package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.GpuTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** How long drawing everything in view takes, without any test of what is hidden. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.TerrainRenderer")
abstract class TerrainRendererMixin {
	private static final String DRAW_IN_VIEW = "drawInView(IILde/raindancer118/damascium/engine/Viewpoint;)V";

	@Inject(method = DRAW_IN_VIEW, at = @At("HEAD"))
	private void duel$beginInView(CallbackInfo ci) {
		GpuTimer.beginPass("draw in view");
	}

	@Inject(method = DRAW_IN_VIEW, at = @At("RETURN"))
	private void duel$endInView(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
