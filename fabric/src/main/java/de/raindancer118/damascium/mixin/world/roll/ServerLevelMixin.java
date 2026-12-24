package de.raindancer118.damascium.mixin.world.roll;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.BlockKinds;
import de.raindancer118.damascium.world.RandomTickSections;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Leaves out sections and blocks in which a random tick does nothing. Most random ticks hit stone, and {@link BlockKinds} knows that from
 * the palette. Theorems 23 and 26 of docs/proof/world.md.
 */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Unique
	private static final boolean damascium$IS_UNCHANGED = !ForeignMixins.isChanged(ServerLevel.class, "damascium$airInsteadOfStone");

	@WrapOperation(
			method = "tickChunk",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;isRandomlyTicking()Z"))
	private boolean damascium$askChunk(LevelChunkSection section, Operation<Boolean> isRandomlyTicking,
			@Local(argsOnly = true) LevelChunk chunk, @Local(ordinal = 3) int index) {
		var sections = ((RandomTickSections.Chunk) chunk).damascium$randomTickSections();
		return sections == null ? isRandomlyTicking.call(section) : sections.ticksRandomly(index);
	}

	@WrapOperation(
			method = "tickChunk",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState damascium$airInsteadOfStone(LevelChunkSection section, int x, int y, int z, Operation<BlockState> getBlockState) {
		return damascium$IS_UNCHANGED && BlockKinds.ignoresRandomTicks(section, x, y, z) ? Blocks.AIR.defaultBlockState()
				: getBlockState.call(section, x, y, z);
	}
}
