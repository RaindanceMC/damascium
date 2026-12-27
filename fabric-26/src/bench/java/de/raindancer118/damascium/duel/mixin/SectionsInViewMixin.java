package de.raindancer118.damascium.duel.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.duel.DrawnQuads;
import de.raindancer118.damascium.duel.Duel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Even the sides that look away belong to {@link Duel#everything}. */
@Pseudo
@Mixin(targets = "de.raindancer118.damascium.engine.SectionsInView", remap = false)
abstract class SectionsInViewMixin {
	private static final int ALL_SIDES = 0x7F;

	@ModifyReturnValue(method = "facing", at = @At("RETURN"))
	private static int duel$facing(int sides) {
		return Duel.wantsEverything() ? ALL_SIDES : sides;
	}

	@Inject(method = "write(IJ)I", at = @At("RETURN"))
	private void duel$write(int layer, long to, CallbackInfoReturnable<Integer> cir) {
		if (Duel.isProving()) {
			DrawnQuads.list(layer, to, cir.getReturnValueI());
		}
	}
}
