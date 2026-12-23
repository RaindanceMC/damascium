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
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = StructureManager.class, priority = 2000)
abstract class StructureManagerCheck {
	@Shadow
	@Final
	private LevelAccessor level;

	@WrapMethod(method = "getAllStructuresAt")
	private Map<Structure, LongSet> damascium_duel$references(BlockPos pos, Operation<Map<Structure, LongSet>> find) {
		var found = find.call(pos);
		Checks.same("structures", found.equals(level.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.STRUCTURE_REFERENCES).getAllReferences()), pos::toString);
		return found;
	}
}
