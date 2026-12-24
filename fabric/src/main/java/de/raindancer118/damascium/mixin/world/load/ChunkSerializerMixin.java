package de.raindancer118.damascium.mixin.world.load;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import de.raindancer118.damascium.world.PreparedTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Picks up what the reading thread has made out of the tags of a chunk, see {@link PreparedTag}. */
@Mixin(ChunkSerializer.class)
abstract class ChunkSerializerMixin {
	@WrapOperation(
			method = "read",
			at = @At(
					value = "INVOKE",
					remap = false,
					target = "Lcom/mojang/serialization/Codec;parse(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"))
	private static DataResult<?> damascium$takePrepared(Codec<?> codec, DynamicOps<?> tags, Object tag, Operation<DataResult<?>> parse) {
		var prepared = PreparedTag.take(tag);
		return prepared == null ? parse.call(codec, tags, tag) : (DataResult<?>) prepared.orElseThrow();
	}

	@WrapOperation(
			method = "unpackStructureStart",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/levelgen/structure/StructureStart;loadStaticStart(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceSerializationContext;Lnet/minecraft/nbt/CompoundTag;J)Lnet/minecraft/world/level/levelgen/structure/StructureStart;"))
	private static StructureStart damascium$takeStart(StructurePieceSerializationContext context, CompoundTag tag, long seed,
			Operation<StructureStart> load) {
		var prepared = PreparedTag.take(tag);
		return prepared == null ? load.call(context, tag, seed) : (StructureStart) prepared.orElse(null);
	}
}
