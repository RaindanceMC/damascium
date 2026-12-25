package de.raindancer118.damascium.mixin.effects;

import de.raindancer118.damascium.effects.Splashes;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Boats push the water aside. */
@Mixin(Boat.class)
abstract class BoatMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void damascium$sails(CallbackInfo ci) {
		Splashes.sails((Boat) (Object) this);
	}
}
