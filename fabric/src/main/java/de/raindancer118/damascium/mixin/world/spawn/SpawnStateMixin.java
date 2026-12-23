package de.raindancer118.damascium.mixin.world.spawn;

import de.raindancer118.damascium.world.Draws;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Minecraft makes one for each world and tick. */
@Mixin(NaturalSpawner.SpawnState.class)
abstract class SpawnStateMixin implements Draws.Holder {
	@Unique
	private final Draws damascium$draws = new Draws();

	@Override
	public Draws damascium$draws() {
		return damascium$draws;
	}
}
