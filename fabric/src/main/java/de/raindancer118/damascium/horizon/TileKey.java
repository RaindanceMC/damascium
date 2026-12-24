package de.raindancer118.damascium.horizon;

/** Which tile, in one number: the level in the lowest four bits, then where it is along z and x, counted in tiles of its own size. */
final class TileKey {
	/** Columns along each axis of a tile. */
	static final int SIDE = 64;
	/** The largest places of corners still fit into 16 bits. */
	static final int HIGHEST_LEVEL = 9;
	private static final int LEVEL_BITS = 4;
	private static final int PLACE_BITS = 30;

	private TileKey() {}

	static long of(int level, int x, int z) {
		return (long) x << LEVEL_BITS + PLACE_BITS | (z & (1L << PLACE_BITS) - 1) << LEVEL_BITS | level;
	}

	/** @return the one that a block is in */
	static long at(int level, int blockX, int blockZ) {
		int shift = level + Integer.numberOfTrailingZeros(SIDE);
		return of(level, blockX >> shift, blockZ >> shift);
	}

	static int level(long tile) {
		return (int) tile & (1 << LEVEL_BITS) - 1;
	}

	static int x(long tile) {
		return (int) (tile >> LEVEL_BITS + PLACE_BITS);
	}

	static int z(long tile) {
		return (int) (tile << Long.SIZE - LEVEL_BITS - PLACE_BITS >> Long.SIZE - PLACE_BITS);
	}

	/** @return how many blocks it covers along each axis */
	static int blocks(int level) {
		return SIDE << level;
	}

	static long parent(long tile) {
		return of(level(tile) + 1, x(tile) >> 1, z(tile) >> 1);
	}

	/** @param i 0 to 3, x first */
	static long child(long tile, int i) {
		return of(level(tile) - 1, 2 * x(tile) + (i & 1), 2 * z(tile) + (i >> 1));
	}

	/** @return how many blocks away it is from a place, 0 for whoever stands above it */
	static double distance(long tile, double blockX, double blockZ) {
		int size = blocks(level(tile));
		double west = (double) x(tile) * size;
		double north = (double) z(tile) * size;
		double alongX = Math.max(0, Math.max(west - blockX, blockX - west - size));
		double alongZ = Math.max(0, Math.max(north - blockZ, blockZ - north - size));
		return Math.sqrt(alongX * alongX + alongZ * alongZ);
	}
}
