package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.engine.BlockTraits;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Keeps what the mesher needs to know about a block state in the state itself, so that finding it is one field access instead of a lookup.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin implements BlockTraits.Holder {
	@Unique
	private BlockTraits damascium$traits;

	@Override
	public BlockTraits damascium$traits() {
		return damascium$traits;
	}

	@Override
	public void damascium$traits(BlockTraits traits) {
		damascium$traits = traits;
	}
}
