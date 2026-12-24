package de.raindancer118.damascium.mixin.world.structure;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.RecentChunks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Finds the structures at a position without a new ticket for the chunk, and asks for the whole structure before its pieces. */
@Mixin(StructureManager.class)
abstract class StructureManagerMixin {
	@Unique
	private static final boolean damascium$IS_UNCHANGED = !ForeignMixins.isChanged(StructureManager.class, "damascium$firstTheWhole");

	/** Finished chunks give the same answer for every step before the last one. Theorem 22 of docs/proof/world.md. */
	@WrapOperation(
			method = {"getAllStructuresAt", "fillStartsForStructure"},
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/LevelAccessor;getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;)Lnet/minecraft/world/level/chunk/ChunkAccess;"))
	private ChunkAccess damascium$useTickingChunk(LevelAccessor level, int x, int z, ChunkStatus status, Operation<ChunkAccess> getChunk) {
		if (level instanceof ServerLevel world && world.getServer().isSameThread()
				&& world.getChunkSource() instanceof RecentChunks.Keeper keeper) {
			var chunk = keeper.damascium$getTicking(ChunkPos.asLong(x, z));
			if (chunk != null) {
				return chunk;
			}
		}
		return getChunk.call(level, x, z, status);
	}

	/** Trial chambers and ancient cities have hundreds of pieces. Theorem 25 of docs/proof/world.md. */
	@Inject(method = "structureHasPieceAt", at = @At("HEAD"), cancellable = true)
	private void damascium$firstTheWhole(BlockPos pos, StructureStart start, CallbackInfoReturnable<Boolean> cir) {
		if (damascium$IS_UNCHANGED && start.getStructure() instanceof JigsawStructure && !start.getBoundingBox().isInside(pos)) {
			cir.setReturnValue(false);
		}
	}
}
