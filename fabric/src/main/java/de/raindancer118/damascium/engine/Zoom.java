package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.util.LinearCongruentialGenerator;

/**
 * Which cell of 4x4x4 blocks a block takes its biome from. The same as BiomeManager, which moves the eight cells around
 * every block anew. Here each cell of the grid is only moved once.
 */
final class Zoom {
	private final int width;
	private final double[] moved;
	private final boolean[] known;
	private long seed;
	private int cellX;
	private int cellY;
	private int cellZ;

	Zoom(int width, int layers) {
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

	/** @return the place in the grid: (y * width + z) * width + x */
	int cell(int x, int y, int z) {
		int fromX = x - 2;
		int fromY = y - 2;
		int fromZ = z - 2;
		int first = (((fromY >> 2) - cellY) * width + (fromZ >> 2) - cellZ) * width + (fromX >> 2) - cellX;
		double partX = (fromX & 3) / 4.0;
		double partY = (fromY & 3) / 4.0;
		double partZ = (fromZ & 3) / 4.0;
		int nearest = first;
		double least = Double.POSITIVE_INFINITY;
		// The order decides between two that are equally near
		for (int i = 0; i < 8; i++) {
			int dx = i >> 2;
			int dy = i >> 1 & 1;
			int dz = i & 1;
			int cell = first + (dy * width + dz) * width + dx;
			if (!known[cell]) {
				move(cell, (fromX >> 2) + dx, (fromY >> 2) + dy, (fromZ >> 2) + dz);
			}
			double wayX = partX - dx + moved[3 * cell];
			double wayY = partY - dy + moved[3 * cell + 1];
			double wayZ = partZ - dz + moved[3 * cell + 2];
			double distance = wayZ * wayZ + wayY * wayY + wayX * wayX;
			if (least > distance) {
				least = distance;
				nearest = cell;
			}
		}
		return nearest;
	}

	private void move(int cell, int x, int y, int z) {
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
