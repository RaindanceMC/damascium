package de.raindancer118.damascium.mixin.world.load;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.world.PreparedTag;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@Unique
	private static final boolean damascium$MINECRAFTS = !ForeignMixins.isChanged(ChunkSerializer.class, "damascium$takePrepared");
	@Unique
	private static final boolean damascium$MINECRAFTS_STARTS = !ForeignMixins.isChanged(ChunkSerializer.class, "damascium$takeStart")
			&& !ForeignMixins.isIn(StructureStart.class);
	@Shadow
	@Final
	ServerLevel level;

	/** Runs on the thread that has read the tag, right after that. */
	@ModifyExpressionValue(
			method = "scheduleChunkLoad",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ChunkMap;readChunk(Lnet/minecraft/world/level/ChunkPos;)Ljava/util/concurrent/CompletableFuture;"))
	private CompletableFuture<Optional<CompoundTag>> damascium$prepare(CompletableFuture<Optional<CompoundTag>> read) {
		if (!damascium$MINECRAFTS) {
			return read;
		}
		var biomes = ChunkSerializer.makeBiomeCodec(level.registryAccess().registryOrThrow(Registries.BIOME));
		var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
		var context = StructurePieceSerializationContext.fromLevel(level);
		return read.thenApply(chunk -> {
			chunk.ifPresent(tag -> {
				PreparedTag.prepare(tag, ChunkSerializer.BLOCK_STATE_CODEC, biomes);
				if (damascium$MINECRAFTS_STARTS) {
					PreparedTag.prepareStructures(tag, name -> structures.containsKey(ResourceLocation.tryParse(name)),
							start -> StructureStart.loadStaticStart(context, start, level.getSeed()));
				}
			});
			return chunk;
		});
	}
}
