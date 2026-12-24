package de.raindancer118.damascium.ground;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;

/**
 * Decides for each height of a chunk whether every block there is air unless it is stone. The blocks around a hole cannot change that if
 * all water that the aquifer could find from there stands low enough. Theorem 2 of docs/proof/ground.md.
 */
final class AirHeights {
	private static final byte YES = 1;
	private static final byte NO = 2;
	/** How far below a block all water has to stand before it does not matter that some of it is higher than the rest. */
	private static final int CERTAIN_DEPTH_BLOCKS = 5;
	/** The height of the cells in which the aquifer has one place with water each. */
	private static final int LAYER_BLOCKS = 12;

	private final Aquifer aquifer;
	private final Aquifer.FluidPicker fluids;
	private final int x;
	private final int z;
	private final int bottom;
	/** By height, zero if nobody has asked yet. */
	private final byte[] answers;
	/** The lowest and highest water level around the chunk, by layer of the aquifer. */
	private final int firstLayer;
	private final int[] lowestLevels;
	private final int[] highestLevels;
	private final boolean[] isKnown;

	/**
	 * @param x of any block in the chunk
	 * @param z of the same block
	 */
	AirHeights(Aquifer aquifer, Aquifer.FluidPicker fluids, int x, int z, int bottom, int height) {
		this.aquifer = aquifer;
		this.fluids = fluids;
		this.x = x;
		this.z = z;
		this.bottom = bottom;
		answers = new byte[height];
		firstLayer = Math.floorDiv(bottom + 1, LAYER_BLOCKS) - 1;
		int layers = Math.floorDiv(bottom + height, LAYER_BLOCKS) + 2 - firstLayer;
		lowestLevels = new int[layers];
		highestLevels = new int[layers];
		isKnown = new boolean[layers];
	}

	/** Below the sea most holes are full of water, so there the answer is usually no. */
	boolean isAirAt(int y) {
		int index = y - bottom;
		if (answers[index] == 0) {
			answers[index] = compute(y) ? YES : NO;
		}
		return answers[index] == YES;
	}

	private boolean compute(int y) {
		var fluid = fluids.computeFluid(x, y, z);
		if (!(aquifer instanceof Aquifer.NoiseBasedAquifer noiseBased)) {
			return fluid.at(y) == Blocks.AIR.defaultBlockState();
		}
		// Also rules out lava
		if (y < fluid.fluidLevel) {
			return false;
		}
		int ownLayer = Math.floorDiv(y + 1, LAYER_BLOCKS) - firstLayer;
		int lowest = Integer.MAX_VALUE;
		int highest = Integer.MIN_VALUE;
		for (int layer = ownLayer - 1; layer <= ownLayer + 1; layer++) {
			computeLayer(noiseBased, layer);
			lowest = Math.min(lowest, lowestLevels[layer]);
			highest = Math.max(highest, highestLevels[layer]);
		}
		return isAir(y, lowest, highest);
	}

	/**
	 * @param lowest the lowest water level of all places in reach
	 * @param highest the highest one
	 */
	static boolean isAir(int y, int lowest, int highest) {
		return highest <= y - CERTAIN_DEPTH_BLOCKS || highest <= y && lowest == highest;
	}

	private void computeLayer(Aquifer.NoiseBasedAquifer aquifer, int layer) {
		if (isKnown[layer]) {
			return;
		}
		isKnown[layer] = true;
		int lowest = Integer.MAX_VALUE;
		int highest = Integer.MIN_VALUE;
		int gridY = layer + firstLayer;
		for (int gridX = (x >> 4) - 1; gridX <= (x >> 4) + 1; gridX++) {
			for (int gridZ = (z >> 4) - 1; gridZ <= (z >> 4) + 1; gridZ++) {
				int level = fluidLevel(aquifer, gridX, gridY, gridZ);
				lowest = Math.min(lowest, level);
				highest = Math.max(highest, level);
			}
		}
		lowestLevels[layer] = lowest;
		highestLevels[layer] = highest;
	}

	/** Finds the place with water in a cell like Minecraft does, and leaves it in the cache of the aquifer. */
	private static int fluidLevel(Aquifer.NoiseBasedAquifer aquifer, int gridX, int gridY, int gridZ) {
		int index = aquifer.getIndex(gridX, gridY, gridZ);
		long position = aquifer.aquiferLocationCache[index];
		if (position == Long.MAX_VALUE) {
			var random = aquifer.positionalRandomFactory.at(gridX, gridY, gridZ);
			position = BlockPos.asLong(gridX * 16 + random.nextInt(10), gridY * LAYER_BLOCKS + random.nextInt(9),
					gridZ * 16 + random.nextInt(10));
			aquifer.aquiferLocationCache[index] = position;
		}
		return aquifer.getAquiferStatus(position).fluidLevel;
	}
}
