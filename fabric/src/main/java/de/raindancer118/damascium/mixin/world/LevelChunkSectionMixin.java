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

/**
 * Lets every section remember the {@link BlockKinds} of its palette, and answers for sections with a single block without looking up the
 * place.
 */
@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin implements BlockKinds.SectionHolder {
	@Shadow
	@Final
	private PalettedContainer<BlockState> states;
	@Unique
	private BlockKinds.PaletteKinds damascium$paletteKinds;

	@Override
	public BlockKinds.PaletteKinds damascium$paletteKinds() {
		return damascium$paletteKinds;
	}

	@Override
	public void damascium$setPaletteKinds(BlockKinds.PaletteKinds seen) {
		damascium$paletteKinds = seen;
	}

	@Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
	private void damascium$sameEverywhere(int x, int y, int z, CallbackInfoReturnable<BlockState> cir) {
		if (states.data.palette() instanceof SingleValuePalette<BlockState> palette && palette.value != null) {
			cir.setReturnValue(palette.value);
		}
	}

	/** Reading fills the same palette with other states. */
	@Inject(method = "read", at = @At("RETURN"))
	private void damascium$forget(FriendlyByteBuf buffer, CallbackInfo ci) {
		damascium$paletteKinds = null;
	}
}
