package de.raindancer118.damascium.mixin.world.spawn;

import de.raindancer118.damascium.world.SpawnDraws;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Minecraft makes one for each world and tick. */
@Mixin(NaturalSpawner.SpawnState.class)
abstract class SpawnStateMixin implements SpawnDraws.Holder {
	@Unique
	private final SpawnDraws damascium$draws = new SpawnDraws();

	@Override
	public SpawnDraws damascium$draws() {
		return damascium$draws;
	}
}
