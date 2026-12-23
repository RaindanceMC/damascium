package de.raindancer118.damascium.mixin.world.roll;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.Foreign;
import de.raindancer118.damascium.world.Kinds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Most random ticks hit stone, and the palette knows that. docs/proof/world.md, theorem 23. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Unique
	private static final boolean damascium$MINECRAFTS = !Foreign.isChanged(ServerLevel.class, "damascium$airInsteadOfStone");

	@WrapOperation(method = "tickChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"))
	private BlockState damascium$airInsteadOfStone(LevelChunkSection section, int x, int y, int z, Operation<BlockState> find) {
		return damascium$MINECRAFTS && Kinds.isCalm(section, x, y, z) ? Blocks.AIR.defaultBlockState() : find.call(section, x, y, z);
	}
}
