package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.GpuTimer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What the far terrain of Damascium costs without a shader pack. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.horizon.Horizon")
abstract class HorizonMixin {
	@Inject(method = "draw", at = @At("HEAD"))
	private void duel$begin(Matrix4f view, Matrix4f projection, Vec3 camera, CallbackInfo ci) {
		GpuTimer.beginPass("far terrain");
	}

	@Inject(method = "draw", at = @At("RETURN"))
	private void duel$end(Matrix4f view, Matrix4f projection, Vec3 camera, CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
