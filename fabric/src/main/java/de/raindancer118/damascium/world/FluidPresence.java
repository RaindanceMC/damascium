package de.raindancer118.damascium.world;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/**
 * Finds out from the palettes of whole sections that there is no fluid around an entity, so that Minecraft does not have to look at every
 * block it touches. Lemma "fluids" of docs/proof/world.md.
 */
public final class FluidPresence {
	/** How much smaller {@code Entity.updateFluidHeightAndDoFluidPushing} makes the box of the entity. */
	private static final double MARGIN = 0.001;

	private FluidPresence() {}

	/**
	 * @param bounds the box of an entity
	 * @return true if none of the blocks in there has a fluid, false if one may have
	 */
	public static boolean hasNoFluid(Level level, AABB bounds) {
		if (level.isDebug()) {
			return false;
		}
		var box = bounds.deflate(MARGIN);
		int fromX = Mth.floor(box.minX) >> 4, toX = Mth.ceil(box.maxX) - 1 >> 4;
		int fromY = Mth.floor(box.minY) >> 4, toY = Mth.ceil(box.maxY) - 1 >> 4;
		int fromZ = Mth.floor(box.minZ) >> 4, toZ = Mth.ceil(box.maxZ) - 1 >> 4;
		for (int x = fromX; x <= toX; x++) {
			for (int z = fromZ; z <= toZ; z++) {
				var chunk = level.getChunkSource().getChunkNow(x, z);
				if (chunk == null || chunk.getClass() != LevelChunk.class || mayHaveFluid(chunk, fromY, toY)) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean mayHaveFluid(LevelChunk chunk, int fromSectionY, int toSectionY) {
		int last = Math.min(toSectionY, chunk.getMaxSection() - 1);
		for (int y = Math.max(fromSectionY, chunk.getMinSection()); y <= last; y++) {
			var section = chunk.getSection(chunk.getSectionIndexFromSectionY(y));
			if ((BlockKinds.inSection(section) & BlockKinds.FLUID) != 0) {
				return true;
			}
		}
		return false;
	}
}
