package de.raindancer118.damascium.duel.check.mixin;

import de.raindancer118.damascium.duel.check.Compare;
import de.raindancer118.damascium.world.FluidPresence;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** That there is no water or lava where nobody looks for it. */
@Mixin(value = FluidPresence.class, remap = false)
abstract class FluidPresenceCheck {
	@Inject(method = "hasNoFluid", at = @At("RETURN"))
	private static void duel$dry(Level level, AABB bounds, CallbackInfoReturnable<Boolean> cir) {
		Compare.dry(level, bounds, cir.getReturnValue());
	}
}
