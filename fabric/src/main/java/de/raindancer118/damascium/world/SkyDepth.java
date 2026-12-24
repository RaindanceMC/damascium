package de.raindancer118.damascium.world;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Finds out how far down the light of the sky falls in each column of a chunk. Minecraft compares the shapes of two blocks at every height,
 * here the bits of {@link BlockKinds} decide nearly all of them. Same result as {@link ChunkSkyLightSources#fillFrom}. Theorem 1 of
 * docs/proof/world.md.
 */
public final class SkyDepth {
	private static final int COLUMNS = 16 * 16;
	private static final int BLOCKS_PER_SECTION = 16 * 16 * 16;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	private final ChunkAccess chunk;
	private final int[] depths = new int[COLUMNS];
	/** The lowest block of the section above, by column. */
	private final BlockState[] above = new BlockState[COLUMNS];
	/** Palette indices of the current section. */
	private final int[] blocks = new int[BLOCKS_PER_SECTION];
	private final BlockPos.MutableBlockPos upperPos = new BlockPos.MutableBlockPos();
	private final BlockPos.MutableBlockPos lowerPos = new BlockPos.MutableBlockPos();

	private SkyDepth(ChunkAccess chunk) {
		this.chunk = chunk;
	}

	/**
	 * @param floor the result for columns in which nothing stops the light
	 * @return the lowest height with light by x + 16 z
	 */
	public static int[] compute(ChunkAccess chunk, int floor) {
		return new SkyDepth(chunk).findDepths(floor);
	}

	private int[] findDepths(int floor) {
		Arrays.fill(depths, floor);
		Arrays.fill(above, AIR);
		var openColumns = new int[COLUMNS];
		Arrays.setAll(openColumns, column -> column);
		int openCount = COLUMNS;
		for (int index = chunk.getHighestFilledSectionIndex(); index >= 0 && openCount > 0; index--) {
			var section = chunk.getSection(index);
			if (section.hasOnlyAir()) {
				// Minecraft does not look at the edge above such a section either
				Arrays.fill(above, AIR);
			} else {
				int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
				openCount = descend(section.getStates().data, bottom, openColumns, openCount);
			}
		}
		return depths;
	}

	/**
	 * Follows the light through one section.
	 *
	 * @param openColumns the columns that the light has come down so far, in the first places. The others are taken out
	 * @return how many of them are still open below the section
	 */
	private int descend(PalettedContainer.Data<BlockState> data, int bottom, int[] openColumns, int openCount) {
		var palette = data.palette();
		boolean isUniform = data.storage() instanceof ZeroBitStorage;
		if (!isUniform) {
			data.storage().unpack(blocks);
		}
		int stillOpen = 0;
		for (int i = 0; i < openCount; i++) {
			int column = openColumns[i];
			var upper = above[column];
			int upperKinds = BlockKinds.of(upper);
			int lastBlock = -1;
			int y = 15;
			for (; y >= 0; y--) {
				int block = isUniform ? 0 : blocks[y << 8 | column];
				if (block == lastBlock && letsLightThroughItself(upperKinds)) {
					continue;
				}
				lastBlock = block;
				var state = palette.valueFor(block);
				int kinds = BlockKinds.of(state);
				if (blocksLight(upper, upperKinds, state, kinds, column, bottom + y)) {
					break;
				}
				upper = state;
				upperKinds = kinds;
			}
			if (y >= 0) {
				depths[column] = bottom + y + 1;
			} else {
				above[column] = upper;
				openColumns[stillOpen++] = column;
			}
		}
		return stillOpen;
	}

	/** @return true if light gets through any number of such blocks on top of each other */
	private static boolean letsLightThroughItself(int kinds) {
		return (kinds & (BlockKinds.DIMS_LIGHT | BlockKinds.DEPENDS_ON_PLACE)) == 0 && BlockKinds.isOpen(kinds, Direction.UP)
				&& BlockKinds.isOpen(kinds, Direction.DOWN);
	}

	/** @return true if light from the upper block does not get into the one below it at this height */
	private boolean blocksLight(BlockState upper, int upperKinds, BlockState lower, int lowerKinds, int column, int y) {
		if (((upperKinds | lowerKinds) & BlockKinds.DEPENDS_ON_PLACE) == 0) {
			if ((lowerKinds & BlockKinds.DIMS_LIGHT) != 0) {
				return true;
			}
			if (BlockKinds.isOpen(upperKinds, Direction.DOWN) && BlockKinds.isOpen(lowerKinds, Direction.UP)) {
				return false;
			}
		}
		lowerPos.set(column & 15, y, column >> 4);
		upperPos.set(column & 15, y + 1, column >> 4);
		return lower.getLightBlock(chunk, lowerPos) != 0
				|| Shapes.faceShapeOccludes(LightEngine.getOcclusionShape(chunk, upperPos, upper, Direction.DOWN),
						LightEngine.getOcclusionShape(chunk, lowerPos, lower, Direction.UP));
	}
}
