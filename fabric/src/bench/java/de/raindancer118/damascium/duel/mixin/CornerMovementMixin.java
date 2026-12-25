package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.engine.PlainPasses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets {@link PlainPasses} switch off the culling of single quads. */
@Mixin(targets = "de.raindancer118.damascium.engine.CornerMovement", remap = false)
abstract class CornerMovementMixin {
	@Shadow
	private float allowed;
	@Shadow
	private float farthest;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void duel$cullNothing(CallbackInfo ci) {
		float usual = allowed;
		allowed = PlainPasses.movement(usual);
		if (allowed != usual) {
			farthest = allowed;
		}
	}
}
