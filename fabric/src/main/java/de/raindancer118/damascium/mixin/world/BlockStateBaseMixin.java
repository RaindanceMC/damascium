package de.raindancer118.damascium.mixin.world;

import de.raindancer118.damascium.world.BlockKinds;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets every block state remember its {@link BlockKinds} until Minecraft computes the cache of the state again. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin implements BlockKinds.Holder {
	@Unique
	private int damascium$kinds;

	@Override
	public int damascium$kinds() {
		return damascium$kinds;
	}

	@Override
	public void damascium$setKinds(int kinds) {
		damascium$kinds = kinds;
	}

	@Inject(method = "initCache", at = @At("RETURN"))
	private void damascium$forget(CallbackInfo ci) {
		damascium$kinds = 0;
	}
}
