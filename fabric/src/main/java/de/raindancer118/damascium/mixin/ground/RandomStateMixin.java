package de.raindancer118.damascium.mixin.ground;

import de.raindancer118.damascium.ground.Blueprint;
import de.raindancer118.damascium.ground.AquiferLevels;
import java.util.List;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(RandomState.class)
abstract class RandomStateMixin implements AquiferLevels.Owner, Blueprint.Owner {
	@Unique
	private AquiferLevels damascium$springs;
	@Unique
	private List<Blueprint> damascium$blueprints = List.of();

	@Override
	public AquiferLevels damascium$springs() {
		return damascium$springs;
	}

	@Override
	public void damascium$springs(AquiferLevels springs) {
		damascium$springs = springs;
	}

	@Override
	public List<Blueprint> damascium$blueprints() {
		return damascium$blueprints;
	}

	@Override
	public void damascium$blueprints(List<Blueprint> blueprints) {
		damascium$blueprints = blueprints;
	}
}
