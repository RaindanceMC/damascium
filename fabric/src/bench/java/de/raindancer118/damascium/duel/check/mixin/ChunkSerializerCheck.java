package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.duel.check.Checks;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.spongepowered.asm.mixin.Mixin;

/** Structures that were read ahead are the same as those read now. */
@Mixin(value = ChunkSerializer.class, priority = 2000)
abstract class ChunkSerializerCheck {
	@WrapMethod(method = "unpackStructureStart")
	private static Map<Structure, StructureStart> duel$loadAgain(StructurePieceSerializationContext context,
			CompoundTag structures, long seed, Operation<Map<Structure, StructureStart>> unpack) {
		var found = unpack.call(context, structures, seed);
		// Nothing is prepared in a copy
		var again = unpack.call(context, structures.copy(), seed);
		Checks.same("loaded structures", found.keySet().equals(again.keySet()), () -> found.keySet() + " instead of " + again.keySet());
		found.forEach((structure, start) -> Checks.same("starts of structures",
				start.createTag(context, start.getChunkPos()).equals(again.get(structure).createTag(context, start.getChunkPos())),
				() -> structure + " at " + start.getChunkPos()));
		return found;
	}
}
