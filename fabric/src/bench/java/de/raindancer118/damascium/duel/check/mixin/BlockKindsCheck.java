package de.raindancer118.damascium.duel.check.mixin;

import de.raindancer118.damascium.duel.check.Checks;
import de.raindancer118.damascium.world.BlockKinds;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Blocks without random ticks are never one that wants some. */
@Mixin(value = BlockKinds.class, remap = false)
abstract class BlockKindsCheck {
	@Inject(method = "ignoresRandomTicks", at = @At("RETURN"))
	private static void duel$lookAtTheBlock(LevelChunkSection section, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
		var state = section.getBlockState(x, y, z);
		Checks.same("random ticks", !cir.getReturnValue() || !state.isRandomlyTicking() && !state.getFluidState().isRandomlyTicking(),
				state::toString);
	}
}
