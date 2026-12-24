package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.GpuTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** How long the steps of a shader pack take that are not drawn by Minecraft. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.shading.Pipeline", remap = false)
abstract class PipelineMixin {
	@Inject(method = "begin", at = @At("HEAD"))
	private void duel$begin(CallbackInfo ci) {
		GpuTimer.beginPass("clear");
	}

	@Inject(method = "copyDepth", at = @At("HEAD"))
	private void duel$copy(CallbackInfo ci) {
		GpuTimer.beginPass("copy depth");
	}

	@Inject(method = "beginShadow", at = @At("HEAD"))
	private void duel$shadow(CallbackInfo ci) {
		GpuTimer.beginPass("shadow");
	}

	@Inject(method = "beforeTranslucentShadow", at = @At("HEAD"))
	private void duel$copyShadow(CallbackInfo ci) {
		GpuTimer.beginPass("copy shadow");
	}

	@Inject(method = "beginShadow", at = @At("RETURN"))
	private void duel$afterClear(CallbackInfo ci) {
		GpuTimer.endPass();
		GpuTimer.beginPass("shadow things");
	}

	@Inject(method = "end", at = @At("HEAD"))
	private void duel$finish(CallbackInfo ci) {
		GpuTimer.beginPass("final");
	}

	@Inject(method = {"begin", "copyDepth", "beforeTranslucentShadow", "endShadow", "end"}, at = @At("RETURN"))
	private void duel$done(CallbackInfo ci) {
		GpuTimer.endPass();
	}
}
