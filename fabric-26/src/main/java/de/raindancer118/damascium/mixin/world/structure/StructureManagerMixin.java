package de.raindancer118.damascium.mixin.world.structure;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.ChunksAtHand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Finds the structures at a position without a new ticket for the chunk. */
@Mixin(StructureManager.class)
abstract class StructureManagerMixin {
	/**
	 * Finished chunks give the same answer for every step before the last one. Theorem 22 of docs/proof/world.md. The star is there because
	 * one of two methods with this name only calls the other one.
	 */
	@WrapOperation(
			method = {"getAllStructuresAt*", "fillStartsForStructure"},
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/LevelAccessor;getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;)Lnet/minecraft/world/level/chunk/ChunkAccess;"))
	private ChunkAccess damascium$useTickingChunk(LevelAccessor level, int x, int z, ChunkStatus status, Operation<ChunkAccess> getChunk) {
		if (level instanceof ServerLevel world && world.getServer().isSameThread()
				&& world.getChunkSource() instanceof ChunksAtHand keeper) {
			var chunk = keeper.damascium$getTicking(ChunkPos.pack(x, z));
			if (chunk != null) {
				return chunk;
			}
		}
		return getChunk.call(level, x, z, status);
	}
}
