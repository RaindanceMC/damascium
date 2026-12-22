package de.raindancer118.damascium.mixin.world.save;

import de.raindancer118.damascium.world.Packing;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin {
	/** The counts are only added up, so their order does not matter. */
	@Redirect(method = "recalcBlockCounts", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/PalettedContainer;count(Lnet/minecraft/world/level/chunk/PalettedContainer$CountConsumer;)V"))
	private void damascium$count(PalettedContainer<BlockState> states, PalettedContainer.CountConsumer<BlockState> counts) {
		Packing.count(states, counts);
	}
}
