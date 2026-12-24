package de.raindancer118.damascium.mixin.world.save;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.SectionPacking;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Counts the blocks of a section with {@link SectionPacking}. The counts are only added up, so their order does not matter. */
@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin {
	@WrapOperation(
			method = "recalcBlockCounts",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/chunk/PalettedContainer;count(Lnet/minecraft/world/level/chunk/PalettedContainer$CountConsumer;)V"))
	private void damascium$count(PalettedContainer<BlockState> states, PalettedContainer.CountConsumer<BlockState> counts,
			Operation<Void> original) {
		SectionPacking.count(states, counts);
	}
}
