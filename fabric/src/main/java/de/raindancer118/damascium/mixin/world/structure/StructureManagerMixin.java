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

@Mixin(StructureManager.class)
abstract class StructureManagerMixin {
	@Unique
	private static final boolean damascium$MINECRAFTS = !ForeignMixins.isChanged(StructureManager.class, "damascium$firstTheWhole");

	/** What a finished chunk knows of structures is the same before every step. docs/proof/world.md, theorem 22. */
	@WrapOperation(
			method = {"getAllStructuresAt", "fillStartsForStructure"},
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/LevelAccessor;getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;)Lnet/minecraft/world/level/chunk/ChunkAccess;"))
	private ChunkAccess damascium$atHand(LevelAccessor level, int x, int z, ChunkStatus status, Operation<ChunkAccess> find) {
		if (level instanceof ServerLevel world && world.getServer().isSameThread()
				&& world.getChunkSource() instanceof RecentChunks.Keeper keeper) {
			var chunk = keeper.damascium$atHand(ChunkPos.asLong(x, z));
			if (chunk != null) {
				return chunk;
			}
		}
		return find.call(level, x, z, status);
	}

	/** Trial chambers and ancient cities have hundreds of pieces. docs/proof/world.md, theorem 25. */
	@Inject(method = "structureHasPieceAt", at = @At("HEAD"), cancellable = true)
	private void damascium$firstTheWhole(BlockPos pos, StructureStart start, CallbackInfoReturnable<Boolean> cir) {
		if (damascium$MINECRAFTS && start.getStructure() instanceof JigsawStructure && !start.getBoundingBox().isInside(pos)) {
			cir.setReturnValue(false);
		}
	}
}
