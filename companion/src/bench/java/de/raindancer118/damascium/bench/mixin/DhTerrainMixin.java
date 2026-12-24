package de.raindancer118.damascium.bench.mixin;

import com.seibel.distanthorizons.core.render.renderer.LodRenderer;
import de.raindancer118.damascium.bench.GpuTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Times everything that Distant Horizons draws. */
@Mixin(value = LodRenderer.class, remap = false)
abstract class DhTerrainMixin {
	@Inject(method = {"render", "renderDeferred"}, at = @At("HEAD"))
	private void bench$begin(CallbackInfo ci) {
		GpuTimer.beginPass("DH LODs");
	}

	@Inject(method = {"render", "renderDeferred"}, at = @At("RETURN"))
	private void bench$end(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
