package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.duel.Duel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Holds the engine to one of its two ways to draw the terrain, see {@link Duel#everything}. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.Trial")
abstract class TrialMixin {
	@ModifyReturnValue(method = "second", at = @At("RETURN"))
	private boolean duel$choose(boolean second) {
		return Duel.everything == null ? second : Duel.everything;
	}

	/** Nobody asks for the time if the answer is known. */
	@ModifyReturnValue(method = "wantsTime", at = @At("RETURN"))
	private boolean duel$wantsTime(boolean wanted) {
		return wanted && Duel.everything == null;
	}
}
