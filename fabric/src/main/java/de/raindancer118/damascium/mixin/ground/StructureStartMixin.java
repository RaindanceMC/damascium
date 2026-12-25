package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.ground.ParallelFeatures;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;

/** The parts of structures still come one after the other. */
@Mixin(StructureStart.class)
abstract class StructureStartMixin {
	@WrapMethod(method = "placeInChunk")
	private void damascium$oneAfterTheOther(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox box, ChunkPos chunk, Operation<Void> original) {
		synchronized (ParallelFeatures.lockOfStructures()) {
			original.call(level, structures, generator, random, box, chunk);
		}
	}
}
