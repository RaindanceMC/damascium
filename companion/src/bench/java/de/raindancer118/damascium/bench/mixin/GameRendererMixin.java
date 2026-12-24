package de.raindancer118.damascium.bench.mixin;

import de.raindancer118.damascium.bench.GpuTimer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the timer where a frame begins and ends. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void bench$begin(DeltaTracker delta, boolean level, CallbackInfo ci) {
		GpuTimer.beginFrame();
	}

	@Inject(method = "render", at = @At("RETURN"))
	private void bench$end(DeltaTracker delta, boolean level, CallbackInfo ci) {
		GpuTimer.endFrame();
	}
}
