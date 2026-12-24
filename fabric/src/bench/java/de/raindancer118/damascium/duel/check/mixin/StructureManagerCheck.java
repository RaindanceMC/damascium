package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.duel.check.Checks;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Which structures are at a block, and whether one of their pieces is. */
@Mixin(value = StructureManager.class, priority = 2000)
abstract class StructureManagerCheck {
	@Shadow
	@Final
	private LevelAccessor level;

	@WrapMethod(method = "structureHasPieceAt")
	private boolean duel$pieces(BlockPos pos, StructureStart start, Operation<Boolean> has) {
		boolean found = has.call(pos, start);
		Checks.same("pieces of structures", found == start.getPieces().stream().anyMatch(piece -> piece.getBoundingBox().isInside(pos)),
				() -> pos + " in " + start.getBoundingBox());
		return found;
	}

	@WrapMethod(method = "getAllStructuresAt")
	private Map<Structure, LongSet> duel$references(BlockPos pos, Operation<Map<Structure, LongSet>> find) {
		var found = find.call(pos);
		Checks.same("structures",
				found.equals(level.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.STRUCTURE_REFERENCES).getAllReferences()),
				pos::toString);
		return found;
	}
}
