package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.engine.PlainPasses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "de.raindancer118.damascium.engine.PackPainter", remap = false)
abstract class PackPainterMixin {
	@Shadow
	float loose;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void duel$cullNothing(CallbackInfo ci) {
		loose = PlainPasses.loose(loose);
	}

	@ModifyReturnValue(method = "startOpaque", at = @At("RETURN"))
	private boolean duel$choose(boolean depthFirst) {
		return PlainPasses.depthFirst(depthFirst);
	}
}
