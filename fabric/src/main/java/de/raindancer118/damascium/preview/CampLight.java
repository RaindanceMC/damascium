package de.raindancer118.damascium.preview;

import java.util.Arrays;

/** The light around the hut and the fire, spread from block to block like in the game. Everywhere else it only comes from above. */
final class CampLight {
	private static final int SIZE = 40;
	private static final int FROM_X = Scene.HUT_X - SIZE / 2;
	private static final int FROM_Y = 58;
	private static final int FROM_Z = Scene.HUT_Z - SIZE / 2;

	private final byte[] sky = new byte[SIZE * SIZE * SIZE];
	private final byte[] lamps = new byte[SIZE * SIZE * SIZE];

	CampLight(Scene scene) {
		int chunkX = FROM_X >> 4;
		int chunkZ = FROM_Z >> 4;
		int chunksX = (FROM_X + SIZE - 1 >> 4) - chunkX + 1;
		int chunksZ = (FROM_Z + SIZE - 1 >> 4) - chunkZ + 1;
		var columns = new SceneColumn[chunksX * chunksZ];
		Arrays.setAll(columns, i -> scene.column(chunkX + i % chunksX, chunkZ + i / chunksX));
		var isBlocked = new boolean[sky.length];
		for (int y = FROM_Y; y < FROM_Y + SIZE; y++) {
			for (int z = FROM_Z; z < FROM_Z + SIZE; z++) {
				for (int x = FROM_X; x < FROM_X + SIZE; x++) {
					var column = columns[((z >> 4) - chunkZ) * chunksX + (x >> 4) - chunkX];
					int index = index(x, y, z);
					var state = column.at(x & 15, y, z & 15);
					sky[index] = (byte) column.skyFromAbove(x & 15, y, z & 15);
					lamps[index] = (byte) state.getLightEmission();
					isBlocked[index] = SceneColumn.blocksLight(state);
				}
			}
		}
		spread(sky, isBlocked);
		spread(lamps, isBlocked);
	}

	private static void spread(byte[] light, boolean[] isBlocked) {
		int[] steps = {1, -1, SIZE, -SIZE, SIZE * SIZE, -SIZE * SIZE};
		for (int level = 15; level > 1; level--) {
			for (int index = 0; index < light.length; index++) {
				if (light[index] != level) {
					continue;
				}
				int x = index % SIZE;
				int z = index / SIZE % SIZE;
				int y = index / (SIZE * SIZE);
				boolean[] isInside = {x < SIZE - 1, x > 0, z < SIZE - 1, z > 0, y < SIZE - 1, y > 0};
				for (int side = 0; side < 6; side++) {
					if (isInside[side] && !isBlocked[index + steps[side]] && light[index + steps[side]] < level - 1) {
						light[index + steps[side]] = (byte) (level - 1);
					}
				}
			}
		}
	}

	private static int index(int x, int y, int z) {
		return ((y - FROM_Y) * SIZE + z - FROM_Z) * SIZE + x - FROM_X;
	}

	/** @return whether this knows about a block of the world */
	static boolean contains(int x, int y, int z) {
		return x >= FROM_X && x < FROM_X + SIZE && y >= FROM_Y && y < FROM_Y + SIZE && z >= FROM_Z && z < FROM_Z + SIZE;
	}

	/**
	 * @param y of the lowest block of the section.
	 * @return whether this knows about any of its blocks
	 */
	static boolean touches(int chunkX, int y, int chunkZ) {
		int x = chunkX << 4;
		int z = chunkZ << 4;
		return y < FROM_Y + SIZE && y + 16 > FROM_Y && x < FROM_X + SIZE && x + 16 > FROM_X && z < FROM_Z + SIZE && z + 16 > FROM_Z;
	}

	int sky(int x, int y, int z) {
		return sky[index(x, y, z)];
	}

	int lamps(int x, int y, int z) {
		return lamps[index(x, y, z)];
	}
}
