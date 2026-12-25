package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.duel.GpuTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** How long each program of a shader pack takes that works on the whole screen. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.shading.ScreenPasses", remap = false)
abstract class ScreenPassesMixin {
	@WrapOperation(
			method = {"draw", "dispatch"},
			at = @At(value = "INVOKE", target = "Lde/raindancer118/damascium/shading/LinkedProgram;use(I)V"))
	private void duel$begin(@Coerce Object program, int picture, Operation<Void> use) {
		GpuTimer.beginPass(((LinkedProgramAccessor) program).duel$name());
		use.call(program, picture);
	}

	@Inject(
			method = "draw",
			at = @At(value = "INVOKE", target = "Lde/raindancer118/damascium/shading/ScreenQuad;draw()V", shift = At.Shift.AFTER))
	private void duel$end(CallbackInfo ci) {
		GpuTimer.endPass();
	}

	@Inject(method = "dispatch", at = @At("RETURN"))
	private void duel$endCompute(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
