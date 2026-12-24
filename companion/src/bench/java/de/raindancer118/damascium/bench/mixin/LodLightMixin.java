package de.raindancer118.damascium.bench.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.bench.GpuTimer;
import de.raindancer118.damascium.lod.IrisLods;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Times the lighting of the LODs. */
@Mixin(value = IrisLods.class, remap = false)
abstract class LodLightMixin {
	@WrapOperation(method = "light", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL30C;glDrawArrays(III)V"))
	private static void bench$time(int mode, int first, int count, Operation<Void> draw) {
		GpuTimer.beginPass("LOD light");
		draw.call(mode, first, count);
		GpuTimer.endPass();
	}
}
