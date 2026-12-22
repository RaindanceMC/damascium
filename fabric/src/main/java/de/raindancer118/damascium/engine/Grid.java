package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * The sections around the camera, in slots that wrap around: moving only replaces the columns that left the view.
 * Plain arrays, because the search in {@link Reach} reads them from another thread. It may see a change late, never a
 * broken value, and every change starts a new search.
 */
final class Grid {
	/** Not loaded, or nobody looked through it yet. Counts as open, or built sections behind it would go missing. */
	static final byte UNKNOWN = 0;
	static final byte WAITING = 1;
	static final byte READY = 2;
	/** Every side sees every other side. */
	static final long OPEN = (1L << 36) - 1;
	static final byte HAS_OPAQUE = 1;
	static final byte HAS_TRANSLUCENT = 2;
	private static final long NOWHERE = Long.MIN_VALUE;

	final int distance;
	final int width;
	final int height;
	final int bottom;
	final byte[] state;
	final byte[] content;
	/** Bit from*6+to: light entering at side "from" can leave at side "to" (ordinals of Direction). */
	final long[] sight;
	private final long[] columns;

	Grid(int distance, int bottom, int height) {
		this.distance = distance;
		this.width = 2 * distance + 3;
		this.height = height;
		this.bottom = bottom;
		columns = new long[width * width];
		Arrays.fill(columns, NOWHERE);
		state = new byte[slots()];
		content = new byte[slots()];
		sight = new long[slots()];
	}

	int slots() {
		return width * width * height;
	}

	static long column(int x, int z) {
		return x & 0xFFFFFFFFL | (long) z << 32;
	}

	static int columnX(long column) {
		return (int) column;
	}

	static int columnZ(long column) {
		return (int) (column >> 32);
	}

	private int columnIndex(int x, int z) {
		return Math.floorMod(z, width) * width + Math.floorMod(x, width);
	}

	/** @return the slot, or -1 if the grid does not cover this section right now */
	int slot(int x, int y, int z) {
		int level = y - bottom;
		int index = columnIndex(x, z);
		return level < 0 || level >= height || columns[index] != column(x, z) ? -1 : index * height + level;
	}

	int x(int slot) {
		return columnX(columns[slot / height]);
	}

	int y(int slot) {
		return slot % height + bottom;
	}

	int z(int slot) {
		return columnZ(columns[slot / height]);
	}

	interface Replaced {
		void column(int firstSlot, int x, int z);
	}

	/** Assigns every slot to the position it has around this centre and reports the columns that changed. */
	void center(int centerX, int centerZ, Replaced replaced) {
		int reach = width / 2;
		for (int z = centerZ - reach; z <= centerZ + reach; z++) {
			for (int x = centerX - reach; x <= centerX + reach; x++) {
				int index = columnIndex(x, z);
				if (columns[index] != column(x, z)) {
					columns[index] = column(x, z);
					int first = index * height;
					Arrays.fill(state, first, first + height, UNKNOWN);
					Arrays.fill(content, first, first + height, (byte) 0);
					Arrays.fill(sight, first, first + height, 0);
					replaced.column(first, x, z);
				}
			}
		}
	}
}
