package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.engine.Traits;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin implements Traits.Holder {
	@Unique
	private Traits damascium$traits;

	@Override
	public Traits damascium$traits() {
		return damascium$traits;
	}

	@Override
	public void damascium$traits(Traits traits) {
		damascium$traits = traits;
	}
}
