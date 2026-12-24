package de.raindancer118.damascium.world;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/** Whether there is any fluid around, by whole sections. */
public final class FluidPresence {
	private FluidPresence() {
	}

	/** @return true if no block that Entity.updateFluidHeightAndDoFluidPushing looks at has a fluid */
	public static boolean areFarFrom(Level level, AABB bounds) {
		if (level.isDebug()) {
			return false;
		}
		var box = bounds.deflate(0.001);
		int fromX = Mth.floor(box.minX) >> 4, toX = Mth.ceil(box.maxX) - 1 >> 4;
		int fromY = Mth.floor(box.minY) >> 4, toY = Mth.ceil(box.maxY) - 1 >> 4;
		int fromZ = Mth.floor(box.minZ) >> 4, toZ = Mth.ceil(box.maxZ) - 1 >> 4;
		for (int x = fromX; x <= toX; x++) {
			for (int z = fromZ; z <= toZ; z++) {
				var chunk = level.getChunkSource().getChunkNow(x, z);
				if (chunk == null || chunk.getClass() != LevelChunk.class) {
					return false;
				}
				for (int y = Math.max(fromY, level.getMinSection()); y <= Math.min(toY, level.getMaxSection() - 1); y++) {
					if ((BlockKinds.in(chunk.getSection(chunk.getSectionIndexFromSectionY(y))) & BlockKinds.FLUID) != 0) {
						return false;
					}
				}
			}
		}
		return true;
	}
}
