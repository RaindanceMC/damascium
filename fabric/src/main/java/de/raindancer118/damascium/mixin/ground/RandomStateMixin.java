package de.raindancer118.damascium.mixin.ground;

import de.raindancer118.damascium.ground.Springs;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(RandomState.class)
abstract class RandomStateMixin implements Springs.Owner {
	@Unique
	private Springs damascium$springs;

	@Override
	public Springs damascium$springs() {
		return damascium$springs;
	}

	@Override
	public void damascium$springs(Springs springs) {
		damascium$springs = springs;
	}
}
