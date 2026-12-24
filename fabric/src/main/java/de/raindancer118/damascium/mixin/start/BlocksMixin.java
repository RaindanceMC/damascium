package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.memory.SturdyFaces;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Empties {@link SturdyFaces} once all block states have their answers. */
@Mixin(Blocks.class)
abstract class BlocksMixin {
	@Inject(method = "rebuildCache", at = @At("RETURN"))
	private static void damascium$forgetAnswers(CallbackInfo ci) {
		SturdyFaces.clear();
	}
}
