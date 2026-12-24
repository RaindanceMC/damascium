package de.raindancer118.damascium.mixin.memory;

import de.raindancer118.damascium.memory.BlockCaches;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Empties the pools of {@link BlockCaches} once all block states have their caches. */
@Mixin(Blocks.class)
abstract class BlocksMixin {
	@Inject(method = "rebuildCache", at = @At("RETURN"))
	private static void damascium$forget(CallbackInfo ci) {
		BlockCaches.clear();
	}
}
