package de.raindancer118.damascium.mixin.memory;

import de.raindancer118.damascium.memory.BlockCaches;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets block states share equal caches, see {@link BlockCaches}. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@Shadow
	protected BlockBehaviour.BlockStateBase.Cache cache;

	@Inject(method = "initCache", at = @At("RETURN"))
	private void damascium$share(CallbackInfo ci) {
		if (cache != null) {
			cache = BlockCaches.intern(cache);
		}
	}
}
