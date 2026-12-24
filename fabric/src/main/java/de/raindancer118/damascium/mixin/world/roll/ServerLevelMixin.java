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

/** Most random ticks hit stone, and the palette knows that. docs/proof/world.md, theorems 23 and 26. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Unique
	private static final boolean damascium$MINECRAFTS = !ForeignMixins.isChanged(ServerLevel.class, "damascium$airInsteadOfStone");

	@WrapOperation(
			method = "tickChunk",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;isRandomlyTicking()Z"))
	private boolean damascium$theChunkKnows(LevelChunkSection section, Operation<Boolean> ask, @Local(argsOnly = true) LevelChunk chunk,
			@Local(ordinal = 3) int index) {
		var restless = ((RandomTickSections.Chunk) chunk).damascium$restless();
		return restless == null ? ask.call(section) : restless.has(index);
	}

	@WrapOperation(
			method = "tickChunk",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState damascium$airInsteadOfStone(LevelChunkSection section, int x, int y, int z, Operation<BlockState> find) {
		return damascium$MINECRAFTS && BlockKinds.isCalm(section, x, y, z) ? Blocks.AIR.defaultBlockState() : find.call(section, x, y, z);
	}
}
