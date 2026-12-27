package de.raindancer118.damascium.mixin.world.load;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.ForeignMixins;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Loads the structures that start in a chunk on the thread that has just taken its file apart, so that the server thread only has to pick
 * them up. Their templates may have to be read from disk. Theorem 27 of docs/proof/world.md.
 */
@Mixin(SerializableChunkData.class)
abstract class SerializableChunkDataMixin {
	@Unique
	private static final boolean damascium$IS_UNCHANGED = !ForeignMixins.isIn(SerializableChunkData.class)
			&& !ForeignMixins.isIn(StructureStart.class);
	@Shadow
	@Final
	private CompoundTag structureData;
	/** Null if there are none, if they could not be loaded, or once somebody has taken them. */
	@Unique
	private Map<Structure, StructureStart> damascium$starts;

	@Shadow
	private static Map<Structure, StructureStart> unpackStructureStart(StructurePieceSerializationContext context, CompoundTag tag,
			long seed) {
		throw new AssertionError();
	}

	@ModifyReturnValue(method = "parse", at = @At("RETURN"))
	private static SerializableChunkData damascium$loadStarts(SerializableChunkData chunk,
			@Local(argsOnly = true) LevelHeightAccessor height) {
		if (damascium$IS_UNCHANGED && chunk != null && height instanceof ServerLevel level) {
			((SerializableChunkDataMixin) (Object) chunk).damascium$loadStarts(level);
		}
		return chunk;
	}

	@Unique
	private void damascium$loadStarts(ServerLevel level) {
		if (structureData.getCompoundOrEmpty("starts").isEmpty()) {
			return;
		}
		try {
			damascium$starts = unpackStructureStart(StructurePieceSerializationContext.fromLevel(level), structureData, level.getSeed());
		} catch (RuntimeException broken) {
			// The server thread fails in the same way and reports it
			damascium$starts = null;
		}
	}

	/** Gives them away only once, because the server counts in each start how many chunks refer to it. */
	@WrapOperation(
			method = "read",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/chunk/storage/SerializableChunkData;unpackStructureStart(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceSerializationContext;Lnet/minecraft/nbt/CompoundTag;J)Ljava/util/Map;"))
	private Map<Structure, StructureStart> damascium$takeStarts(StructurePieceSerializationContext context, CompoundTag tag, long seed,
			Operation<Map<Structure, StructureStart>> load) {
		var ready = damascium$starts;
		damascium$starts = null;
		return ready != null ? ready : load.call(context, tag, seed);
	}
}
