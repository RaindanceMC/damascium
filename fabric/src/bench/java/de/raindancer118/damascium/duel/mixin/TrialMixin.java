package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.engine.PlainPasses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "de.raindancer118.damascium.engine.Trial", remap = false)
abstract class TrialMixin {
	@ModifyReturnValue(method = "second", at = @At("RETURN"))
	private boolean duel$choose(boolean second) {
		return PlainPasses.second(second);
	}

	/** Nobody asks for the time if the answer is known. */
	@ModifyReturnValue(method = "wantsTime", at = @At("RETURN"))
	private boolean duel$wantsTime(boolean wanted) {
		return wanted && PlainPasses.everythingInView == null;
	}
}
