package de.raindancer118.damascium.bench.mixin;

import de.raindancer118.damascium.bench.GpuTimer;
import de.raindancer118.damascium.bench.PassStats;
import java.util.ArrayDeque;
import net.irisshaders.iris.gl.GLDebug;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Times every pass that Iris gives a name. */
@Mixin(value = GLDebug.class, remap = false)
abstract class IrisDebugMixin {
	@Unique
	private static final ArrayDeque<String> bench$open = new ArrayDeque<>();

	@Inject(method = "pushGroup", at = @At("HEAD"))
	private static void bench$push(int id, String name, CallbackInfo ci) {
		GpuTimer.beginPass(name);
		bench$open.push(name);
		if (name.startsWith("Terrain")) {
			PassStats.begin(name);
		}
	}

	@Inject(method = "popGroup", at = @At("HEAD"))
	private static void bench$pop(CallbackInfo ci) {
		if (!bench$open.isEmpty()) {
			PassStats.end(bench$open.pop());
		}
		GpuTimer.endPass();
	}
}
