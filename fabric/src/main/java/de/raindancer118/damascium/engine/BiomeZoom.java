package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.util.LinearCongruentialGenerator;

/**
 * Which cell of 4x4x4 blocks a block takes its biome from. The same as BiomeManager, which moves the eight cells around
 * every block anew. Here each cell of the grid is only moved once, and blocks that choose between the same ones share the rest, too.
 */
final class BiomeZoom {
	private final int width;
	private final double[] moved;
	private final boolean[] known;
	private final double[] least = new double[16];
	private final double[] alongX = new double[4];
	private long seed;
	private int cellX;
	private int cellY;
	private int cellZ;

	BiomeZoom(int width, int layers) {
		this.width = width;
		moved = new double[3 * width * width * layers];
		known = new boolean[width * width * layers];
	}

	/** @param cellX and the others the first cell of the grid */
	void open(long seed, int cellX, int cellY, int cellZ) {
		this.seed = seed;
		this.cellX = cellX;
		this.cellY = cellY;
		this.cellZ = cellZ;
		Arrays.fill(known, false);
	}

	/**
	 * Finds the cell for 4x4 blocks of the same height at once. They choose between the same eight.
	 *
	 * @param first the one of the eight with the lowest coordinates, as place in the grid: (y * width + z) * width + x
	 * @param height of the blocks above the middle of that cell, from 0 to 3
	 * @param to the place in the grid of each block's cell, x + 4 z
	 */
	void square(int first, int height, int[] to) {
		Arrays.fill(least, Double.POSITIVE_INFINITY);
		// The order decides between two that are equally near
		for (int i = 0; i < 8; i++) {
			int dx = i >> 2;
			int dy = i >> 1 & 1;
			int dz = i & 1;
			int cell = first + (dy * width + dz) * width + dx;
			if (!known[cell]) {
				move(cell);
			}
			for (int x = 0; x < 4; x++) {
				double wayX = x / 4.0 - dx + moved[3 * cell];
				alongX[x] = wayX * wayX;
			}
			double wayY = height / 4.0 - dy + moved[3 * cell + 1];
			double alongY = wayY * wayY;
			for (int z = 0; z < 4; z++) {
				double wayZ = z / 4.0 - dz + moved[3 * cell + 2];
				double part = wayZ * wayZ + alongY;
				for (int x = 0; x < 4; x++) {
					double distance = part + alongX[x];
					if (least[z << 2 | x] > distance) {
						least[z << 2 | x] = distance;
						to[z << 2 | x] = cell;
					}
				}
			}
		}
	}

	private void move(int cell) {
		int x = cellX + cell % width;
		int y = cellY + cell / (width * width);
		int z = cellZ + cell / width % width;
		long state = LinearCongruentialGenerator.next(seed, x);
		state = LinearCongruentialGenerator.next(state, y);
		state = LinearCongruentialGenerator.next(state, z);
		state = LinearCongruentialGenerator.next(state, x);
		state = LinearCongruentialGenerator.next(state, y);
		state = LinearCongruentialGenerator.next(state, z);
		moved[3 * cell] = distance(state);
		state = LinearCongruentialGenerator.next(state, seed);
		moved[3 * cell + 1] = distance(state);
		moved[3 * cell + 2] = distance(LinearCongruentialGenerator.next(state, seed));
		known[cell] = true;
	}

	private static double distance(long random) {
		return (Math.floorMod(random >> 24, 1024) / 1024.0 - 0.5) * 0.9;
	}
}
