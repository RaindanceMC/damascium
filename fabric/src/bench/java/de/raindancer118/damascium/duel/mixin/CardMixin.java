package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.GpuTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.TerrainRenderer")
abstract class CardMixin {
	@Inject(method = "drawInView", at = @At("HEAD"))
	private void duel$drawInView(CallbackInfo ci) {
		GpuTimer.beginPass("draw in view");
	}
}
