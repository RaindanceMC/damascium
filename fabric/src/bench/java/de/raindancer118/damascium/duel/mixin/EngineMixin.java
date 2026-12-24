package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Twin;
import de.raindancer118.damascium.engine.PlainPasses;
import de.raindancer118.damascium.shading.TerrainPasses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hands the engine a shader pack that looks like Minecraft, see {@link PlainPasses}. */
@Mixin(targets = "de.raindancer118.damascium.engine.Engine", remap = false)
abstract class EngineMixin {
	@Inject(method = "passes", at = @At("RETURN"), cancellable = true)
	private static void duel$plainPack(CallbackInfoReturnable<TerrainPasses> result) {
		if (Twin.isPack()) {
			result.setReturnValue(PlainPasses.current);
		}
	}
}
