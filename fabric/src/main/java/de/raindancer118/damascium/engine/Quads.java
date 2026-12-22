package de.raindancer118.damascium.engine;

import java.util.Arrays;

/** How a quad is stored: four corners of 16 bytes, position in 1/2048 block, UV in 1/65536 of the atlas. */
final class Quads {
	static final int CORNER_INTS = 4;
	static final int INTS = 4 * CORNER_INTS;
	static final int BYTES = 4 * INTS;
	/** Quads the graphics card handles at once. Every section starts with a new block. */
	static final int BLOCK = 32;

	/** Sides a quad can face. The order lets the sides seen from above usually merge into one draw. */
	static final int DOWN = 0;
	static final int WEST = 1;
	static final int NORTH = 2;
	static final int ANY = 3;
	static final int UP = 4;
	static final int SOUTH = 5;
	static final int EAST = 6;
	static final int SIDES = 7;

	private static final float SCALE = 2048;
	private static final float SHIFT = 8;

	private Quads() {
	}

	static int position(float value) {
		return Math.clamp(Math.round((value + SHIFT) * SCALE), 0, 0xFFFF);
	}

	static float position(int stored) {
		return stored / SCALE - SHIFT;
	}

	static int uv(float value) {
		return Math.clamp(Math.round(value * 65536), 0, 0xFFFF);
	}

	/** @param light packed the way Minecraft does it: block light in the low, sky light in the high half */
	static void corner(int[] to, int at, float x, float y, float z, int abgr, float u, float v, int light) {
		to[at] = position(x) | position(y) << 16;
		to[at + 1] = position(z) | (light & 0xFF) << 16 | (light >> 16 & 0xFF) << 24;
		to[at + 2] = abgr;
		to[at + 3] = uv(u) | uv(v) << 16;
	}

	static int x(int[] quad, int corner) {
		return quad[corner] & 0xFFFF;
	}

	static int y(int[] quad, int corner) {
		return quad[corner] >>> 16;
	}

	static int z(int[] quad, int corner) {
		return quad[corner + 1] & 0xFFFF;
	}

	/** The side a quad can only be seen from, or ANY if it is not parallel to one. */
	static int side(int[] quad, int at) {
		int b = at + CORNER_INTS;
		int c = at + 2 * CORNER_INTS;
		int d = at + 3 * CORNER_INTS;
		boolean flatX = x(quad, at) == x(quad, b) && x(quad, at) == x(quad, c) && x(quad, at) == x(quad, d);
		boolean flatY = y(quad, at) == y(quad, b) && y(quad, at) == y(quad, c) && y(quad, at) == y(quad, d);
		boolean flatZ = z(quad, at) == z(quad, b) && z(quad, at) == z(quad, c) && z(quad, at) == z(quad, d);
		if (!(flatX || flatY || flatZ)) {
			return ANY;
		}
		// Diagonals instead of edges, so a quad with two equal corners still has a normal
		long ax = x(quad, c) - x(quad, at);
		long ay = y(quad, c) - y(quad, at);
		long az = z(quad, c) - z(quad, at);
		long bx = x(quad, d) - x(quad, b);
		long by = y(quad, d) - y(quad, b);
		long bz = z(quad, d) - z(quad, b);
		long normal = flatX ? ay * bz - az * by : flatY ? az * bx - ax * bz : ax * by - ay * bx;
		if (normal == 0) {
			return ANY;
		}
		if (flatX) {
			return normal > 0 ? EAST : WEST;
		}
		if (flatY) {
			return normal > 0 ? UP : DOWN;
		}
		return normal > 0 ? SOUTH : NORTH;
	}

	/**
	 * The order that draws quads of one side front to back. Whoever sees them at all looks against their side, so outer
	 * planes cover inner ones from everywhere. Leaves profit the most: what lies behind them does not get shaded in vain.
	 *
	 * @return the quads by index, null to keep them as they are
	 */
	static int[] outerFirst(int[] quads, int count, int side) {
		if (side == ANY) {
			return null;
		}
		boolean positive = side > ANY;
		long[] keys = new long[count];
		boolean sorted = true;
		for (int i = 0; i < count; i++) {
			int at = i * INTS;
			int plane = plane(quads, at, side);
			keys[i] = (long) (positive ? 0xFFFF - plane : plane) << 32 | i;
			sorted &= i == 0 || keys[i] > keys[i - 1];
		}
		if (sorted) {
			return null;
		}
		Arrays.sort(keys);
		int[] order = new int[count];
		for (int i = 0; i < count; i++) {
			order[i] = (int) keys[i];
		}
		return order;
	}

	/** The smallest corner of the quad's box in 1/32 block, rounded down, 10 bits per axis. */
	static int low(int[] quads, int at) {
		int x = 0xFFFF;
		int y = 0xFFFF;
		int z = 0xFFFF;
		for (int end = at + INTS; at < end; at += CORNER_INTS) {
			x = Math.min(x, x(quads, at));
			y = Math.min(y, y(quads, at));
			z = Math.min(z, z(quads, at));
		}
		return x >> 6 | y >> 6 << 10 | z >> 6 << 20;
	}

	/** The largest corner of the quad's box in 1/32 block, rounded up. */
	static int high(int[] quads, int at) {
		int x = 0;
		int y = 0;
		int z = 0;
		for (int end = at + INTS; at < end; at += CORNER_INTS) {
			x = Math.max(x, x(quads, at));
			y = Math.max(y, y(quads, at));
			z = Math.max(z, z(quads, at));
		}
		return Math.min(x + 63 >> 6, 1023) | Math.min(y + 63 >> 6, 1023) << 10 | Math.min(z + 63 >> 6, 1023) << 20;
	}

	/**
	 * The graphics card handles blocks of 32 quads in any order. Quads that lie on top of each other, like the parts of one
	 * model, have to be in the same one to keep theirs.
	 *
	 * @param quads all facing the same side
	 * @return how many quads from this one on belong to the same place
	 */
	static int together(int[] quads, int count, int[] order, int from, int side) {
		int end = from + 1;
		int first = (order == null ? from : order[from]) * INTS;
		while (end < count) {
			int next = (order == null ? end : order[end]) * INTS;
			if (!samePlace(quads, first, next, side)) {
				break;
			}
			end++;
		}
		return end - from;
	}

	private static boolean samePlace(int[] quads, int a, int b, int side) {
		int c = a + 2 * CORNER_INTS;
		int d = b + 2 * CORNER_INTS;
		boolean sameBlock = x(quads, a) + x(quads, c) >> 12 == x(quads, b) + x(quads, d) >> 12
			&& y(quads, a) + y(quads, c) >> 12 == y(quads, b) + y(quads, d) >> 12
			&& z(quads, a) + z(quads, c) >> 12 == z(quads, b) + z(quads, d) >> 12;
		return sameBlock && (side == ANY || plane(quads, a, side) == plane(quads, b, side));
	}

	/** @return how many empty quads to put before a group of this size, so it does not cross into the next block */
	static int gap(int position, int size) {
		int used = position & BLOCK - 1;
		return size <= BLOCK && used + size > BLOCK ? BLOCK - used : 0;
	}

	private static int plane(int[] quads, int at, int side) {
		return switch (side) {
			case DOWN, UP -> y(quads, at);
			case WEST, EAST -> x(quads, at);
			default -> z(quads, at);
		};
	}
}
