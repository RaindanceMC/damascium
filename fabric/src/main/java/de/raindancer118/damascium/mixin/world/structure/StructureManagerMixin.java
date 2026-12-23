package de.raindancer118.damascium.mixin.world.structure;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.Recent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(StructureManager.class)
abstract class StructureManagerMixin {
	/** What a finished chunk knows of structures is the same before every step. docs/proof/world.md, theorem 22. */
	@WrapOperation(method = {"getAllStructuresAt", "fillStartsForStructure"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;)Lnet/minecraft/world/level/chunk/ChunkAccess;"))
	private ChunkAccess damascium$atHand(LevelAccessor level, int x, int z, ChunkStatus status, Operation<ChunkAccess> find) {
		if (level instanceof ServerLevel world && world.getServer().isSameThread() && world.getChunkSource() instanceof Recent.Keeper keeper) {
			var chunk = keeper.damascium$atHand(ChunkPos.asLong(x, z));
			if (chunk != null) {
				return chunk;
			}
		}
		return find.call(level, x, z, status);
	}
}
