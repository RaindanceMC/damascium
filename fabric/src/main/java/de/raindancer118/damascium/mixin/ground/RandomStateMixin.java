package de.raindancer118.damascium.mixin.ground;

import de.raindancer118.damascium.ground.AquiferLevels;
import de.raindancer118.damascium.ground.Blueprint;
import java.util.List;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Keeps what all chunks of a world share, because this object lives exactly as long as the world and its seed. */
@Mixin(RandomState.class)
abstract class RandomStateMixin implements AquiferLevels.Owner, Blueprint.Owner {
	@Unique
	private AquiferLevels damascium$aquiferLevels;
	@Unique
	private List<Blueprint> damascium$blueprints = List.of();

	@Override
	public AquiferLevels damascium$aquiferLevels() {
		return damascium$aquiferLevels;
	}

	@Override
	public void damascium$setAquiferLevels(AquiferLevels levels) {
		damascium$aquiferLevels = levels;
	}

	@Override
	public List<Blueprint> damascium$blueprints() {
		return damascium$blueprints;
	}

	@Override
	public void damascium$setBlueprints(List<Blueprint> blueprints) {
		damascium$blueprints = blueprints;
	}
}
