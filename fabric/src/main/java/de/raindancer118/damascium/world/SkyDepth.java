package de.raindancer118.damascium.world;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * How far down the light of the sky falls in each column of a chunk, the same as {@link ChunkSkyLightSources#fillFrom}.
 * See docs/proof/world.md, theorem 1.
 */
public final class SkyDepth {
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	private final BlockPos.MutableBlockPos upper = new BlockPos.MutableBlockPos();
	private final BlockPos.MutableBlockPos lower = new BlockPos.MutableBlockPos();
	private final int[] ids = new int[4096];
	private final int[] depths = new int[256];

	private SkyDepth() {}

	/**
	 * @param floor what a column gets if nothing stops the light.
	 * @return by x + 16 z
	 */
	public static int[] of(ChunkAccess chunk, int floor) {
		return new SkyDepth().find(chunk, floor);
	}

	private int[] find(ChunkAccess chunk, int floor) {
		Arrays.fill(depths, floor);
		var above = new BlockState[256];
		Arrays.fill(above, AIR);
		// The columns still open, in the first places
		var open = new int[256];
		Arrays.setAll(open, column -> column);
		int count = 256;
		for (int index = chunk.getHighestFilledSectionIndex(); index >= 0 && count > 0; index--) {
			var section = chunk.getSection(index);
			if (section.hasOnlyAir()) {
				// Minecraft does not look at the edge above such a section either
				Arrays.fill(above, AIR);
				continue;
			}
			int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			var data = section.getStates().data;
			var palette = data.palette();
			boolean same = data.storage() instanceof ZeroBitStorage;
			if (!same) {
				data.storage().unpack(ids);
			}
			int left = 0;
			for (int i = 0; i < count; i++) {
				int column = open[i];
				var upperState = above[column];
				int upperKinds = BlockKinds.of(upperState);
				int lastId = -1;
				int y = 15;
				for (; y >= 0; y--) {
					int id = same ? 0 : ids[y << 8 | column];
					if (id == lastId && (upperKinds & (BlockKinds.DIMS | BlockKinds.PLACED)) == 0
							&& BlockKinds.opens(upperKinds, Direction.UP) && BlockKinds.opens(upperKinds, Direction.DOWN)) {
						continue;
					}
					lastId = id;
					var state = palette.valueFor(id);
					int kinds = BlockKinds.of(state);
					if (stops(chunk, upperState, upperKinds, state, kinds, column, bottom + y)) {
						break;
					}
					upperState = state;
					upperKinds = kinds;
				}
				if (y >= 0) {
					depths[column] = bottom + y + 1;
				} else {
					above[column] = upperState;
					open[left++] = column;
				}
			}
			count = left;
		}
		return depths;
	}

	/** Whether light from above does not get into the block at this height. */
	private boolean stops(BlockGetter level, BlockState upperState, int upperKinds, BlockState state, int kinds, int column, int y) {
		if (((upperKinds | kinds) & BlockKinds.PLACED) == 0) {
			if ((kinds & BlockKinds.DIMS) != 0) {
				return true;
			}
			if (BlockKinds.opens(upperKinds, Direction.DOWN) && BlockKinds.opens(kinds, Direction.UP)) {
				return false;
			}
		}
		lower.set(column & 15, y, column >> 4);
		upper.set(column & 15, y + 1, column >> 4);
		return state.getLightBlock(level, lower) != 0
				|| Shapes.faceShapeOccludes(LightEngine.getOcclusionShape(level, upper, upperState, Direction.DOWN),
						LightEngine.getOcclusionShape(level, lower, state, Direction.UP));
	}
}
