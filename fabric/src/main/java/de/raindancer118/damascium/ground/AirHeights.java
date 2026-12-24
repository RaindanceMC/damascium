package de.raindancer118.damascium.ground;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;

/** At which heights of a chunk there is air wherever there is no stone. docs/proof/ground.md, theorem 2. */
final class AirHeights {
	private static final byte YES = 1;
	private static final byte NO = 2;
	/** How far below a block all water has to be before it does not matter anymore that some of it is higher than the rest. */
	private static final int DEEP = 5;

	private final Aquifer aquifer;
	private final Aquifer.FluidPicker fluids;
	private final int x;
	private final int z;
	private final int bottom;
	private final byte[] heights;
	private final int firstLayer;
	private final int[] lowest;
	private final int[] highest;
	private final boolean[] isKnown;

	/** @param x any block of the chunk */
	AirHeights(Aquifer aquifer, Aquifer.FluidPicker fluids, int x, int z, int bottom, int height) {
		this.aquifer = aquifer;
		this.fluids = fluids;
		this.x = x;
		this.z = z;
		this.bottom = bottom;
		heights = new byte[height];
		firstLayer = Math.floorDiv(bottom + 1, 12) - 1;
		int layers = Math.floorDiv(bottom + height, 12) + 2 - firstLayer;
		lowest = new int[layers];
		highest = new int[layers];
		isKnown = new boolean[layers];
	}

	/** Only worth the question where most holes are full of air: above the sea. */
	boolean isAt(int y) {
		int index = y - bottom;
		if (heights[index] == 0) {
			heights[index] = find(y) ? YES : NO;
		}
		return heights[index] == YES;
	}

	private boolean find(int y) {
		var fluid = fluids.computeFluid(x, y, z);
		if (!(aquifer instanceof Aquifer.NoiseBasedAquifer places)) {
			return fluid.at(y) == Blocks.AIR.defaultBlockState();
		}
		// Which also means that it is not lava
		if (y < fluid.fluidLevel) {
			return false;
		}
		int layer = Math.floorDiv(y + 1, 12) - firstLayer;
		int low = Integer.MAX_VALUE;
		int high = Integer.MIN_VALUE;
		for (int near = layer - 1; near <= layer + 1; near++) {
			look(places, near);
			low = Math.min(low, lowest[near]);
			high = Math.max(high, highest[near]);
		}
		return isAir(y, low, high);
	}

	/** @param low the lowest water level of all places in reach */
	static boolean isAir(int y, int low, int high) {
		return high <= y - DEEP || high <= y && low == high;
	}

	private void look(Aquifer.NoiseBasedAquifer places, int layer) {
		if (isKnown[layer]) {
			return;
		}
		isKnown[layer] = true;
		int low = Integer.MAX_VALUE;
		int high = Integer.MIN_VALUE;
		int gridY = layer + firstLayer;
		for (int gridX = (x >> 4) - 1; gridX <= (x >> 4) + 1; gridX++) {
			for (int gridZ = (z >> 4) - 1; gridZ <= (z >> 4) + 1; gridZ++) {
				int level = level(places, gridX, gridY, gridZ);
				low = Math.min(low, level);
				high = Math.max(high, level);
			}
		}
		lowest[layer] = low;
		highest[layer] = high;
	}

	private static int level(Aquifer.NoiseBasedAquifer places, int gridX, int gridY, int gridZ) {
		int index = places.getIndex(gridX, gridY, gridZ);
		long place = places.aquiferLocationCache[index];
		if (place == Long.MAX_VALUE) {
			var random = places.positionalRandomFactory.at(gridX, gridY, gridZ);
			place = BlockPos.asLong(gridX * 16 + random.nextInt(10), gridY * 12 + random.nextInt(9), gridZ * 16 + random.nextInt(10));
			places.aquiferLocationCache[index] = place;
		}
		return places.getAquiferStatus(place).fluidLevel;
	}
}
