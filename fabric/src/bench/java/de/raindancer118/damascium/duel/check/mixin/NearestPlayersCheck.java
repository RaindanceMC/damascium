package de.raindancer118.damascium.duel.check.mixin;

import de.raindancer118.damascium.duel.check.Checks;
import de.raindancer118.damascium.world.NearestPlayers;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Who is the nearest player. */
@Mixin(value = NearestPlayers.class, remap = false)
abstract class NearestPlayersCheck {
	@Inject(method = "find", at = @At("RETURN"))
	private void duel$askEverybody(Iterable<? extends Entity> all, Predicate<? super Entity> counts, double x, double y, double z,
			CallbackInfoReturnable<Entity> cir) {
		Entity nearest = null;
		for (var one : all) {
			if (counts.test(one) && (nearest == null || one.distanceToSqr(x, y, z) < nearest.distanceToSqr(x, y, z))) {
				nearest = one;
			}
		}
		Checks.same("nearest players", nearest == cir.getReturnValue(), () -> x + " " + y + " " + z);
	}
}
