package de.raindancer118.damascium.mixin.world;

import de.raindancer118.damascium.world.BlockKinds;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin implements BlockKinds.SectionHolder {
	@Shadow
	@Final
	private PalettedContainer<BlockState> states;
	@Unique
	private BlockKinds.Seen damascium$seen;

	@Override
	public BlockKinds.Seen damascium$seen() {
		return damascium$seen;
	}

	@Override
	public void damascium$seen(BlockKinds.Seen seen) {
		damascium$seen = seen;
	}

	/** Many sections consist of a single block, and then there is no need to look for the place. */
	@Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
	private void damascium$sameEverywhere(int x, int y, int z, CallbackInfoReturnable<BlockState> cir) {
		if (states.data.palette() instanceof SingleValuePalette<BlockState> palette && palette.value != null) {
			cir.setReturnValue(palette.value);
		}
	}

	/** Reading fills the same palette with other states. */
	@Inject(method = "read", at = @At("RETURN"))
	private void damascium$forget(FriendlyByteBuf buffer, CallbackInfo ci) {
		damascium$seen = null;
	}
}
