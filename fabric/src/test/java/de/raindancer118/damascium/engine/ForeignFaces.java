package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Faces as Distant Horizons writes them, eight longs each. Two of them are a corner. */
final class ForeignFaces {
	/** For each side the corners as Distant Horizons writes them: which ends of the face along x, y and z they are at, and the push. */
	static final int[][] ENDS = {{1, 5, 4, 0}, {0, 4, 5, 1}, {0, 2, 3, 1}, {1, 3, 2, 0}, {0, 4, 6, 2}, {2, 6, 4, 0}};
	static final int[][] PUSHES = {{0x31, 0x11, 0x13, 0x33}, {0x33, 0x13, 0x11, 0x31}, {0x0F, 0x07, 0x05, 0x0D},
		{0x0D, 0x05, 0x07, 0x0F}, {0x3C, 0x1C, 0x14, 0x34}, {0x34, 0x14, 0x1C, 0x3C}};

	private ForeignFaces() {}

	/**
	 * A rectangle along the grid.
	 * @param alpha bits that it has for certain
	 */
	static long[] plain(Random random, int extent, int alpha) {
		int side = random.nextInt(6);
		int[] low = {random.nextInt(extent), random.nextInt(extent), random.nextInt(extent)};
		int[] size = {random.nextInt(extent), random.nextInt(extent), random.nextInt(extent)};
		int light = random.nextInt(256);
		int bottom = random.nextInt() | alpha << 24;
		int top = side < 2 || random.nextBoolean() ? bottom : random.nextInt() | alpha << 24;
		long look = random.nextInt(32) | side << 8;
		var quad = new long[8];
		for (int i = 0; i < 4; i++) {
			int ends = ENDS[side][i];
			for (int axis = 0; axis < 3; axis++) {
				quad[2 * i] |= (long) (low[axis] + (ends >> axis & 1) * size[axis]) << 16 * axis;
			}
			quad[2 * i] |= (long) (light | PUSHES[side][i] << 8) << 48;
			quad[2 * i + 1] = Integer.toUnsignedLong((ends & 2) == 0 ? bottom : top) | look << 32;
		}
		return quad;
	}

	static ByteBuffer bytes(List<long[]> quads) {
		var data = ByteBuffer.allocateDirect(64 * quads.size()).order(ByteOrder.nativeOrder());
		quads.forEach(quad -> Arrays.stream(quad).forEach(data::putLong));
		return data.flip();
	}
}
