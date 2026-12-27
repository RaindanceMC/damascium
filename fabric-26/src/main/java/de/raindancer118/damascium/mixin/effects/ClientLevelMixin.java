package de.raindancer118.damascium.mixin.effects;

import de.raindancer118.damascium.effects.Hinged;
import de.raindancer118.damascium.effects.Pieces;
import de.raindancer118.damascium.effects.Sway;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What happens to blocks. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "sendBlockUpdated", at = @At("HEAD"))
	private void damascium$turns(BlockPos pos, BlockState before, BlockState now, int flags, CallbackInfo ci) {
		Hinged.changed((ClientLevel) (Object) this, pos, before, now);
	}

	/** NeoForge asks the block first, which may show something of its own. */
	@Inject(
			method = "addDestroyBlockEffect",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/block/state/BlockState;getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"),
			cancellable = true)
	private void damascium$burst(BlockPos pos, BlockState state, CallbackInfo ci) {
		if (Pieces.burst(pos, state)) {
			ci.cancel();
		}
	}

	/** In every tick in which somebody hits a block. */
	@Inject(method = "addBreakingBlockEffects", at = @At("HEAD"))
	private void damascium$hit(BlockPos pos, Direction side, boolean isLoud, CallbackInfo ci) {
		Sway.hit(pos, pos.getX() + 0.5 + side.getStepX(), pos.getZ() + 0.5 + side.getStepZ());
	}
}
