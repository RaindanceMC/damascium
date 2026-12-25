package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.phys.AABB;

/**
 * The sections around the camera, in slots that wrap around: moving only replaces the columns that left the view. Plain arrays, because the
 * search in {@link Reach} reads them from another thread. It may see a change late, never a broken value, and every change starts a new
 * search.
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
	/** Some faces reach into another section. */
	static final byte LEANS_OUT = 4;
	/** Steps to the next section by side, as in Direction. */
	static final int[] DX = {0, 0, 0, 0, -1, 1};
	static final int[] DY = {-1, 1, 0, 0, 0, 0};
	static final int[] DZ = {0, 0, -1, 1, 0, 0};
	private static final long NOWHERE = Long.MIN_VALUE;

	final int distance;
	final int width;
	final int height;
	final int bottom;
	/** The column in the middle. */
	int centerX;
	int centerZ;
	final byte[] state;
	final byte[] content;
	/** Bit from*6+to: light entering at side "from" can leave at side "to" (ordinals of Direction). */
	final long[] sight;
	private final long[] columns;
	/** The four columns next to each one. */
	private final int[] beside;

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
		beside = new int[4 * columns.length];
		for (int i = 0; i < columns.length; i++) {
			int x = i % width;
			int z = i / width;
			beside[4 * i] = columnIndex(x, z - 1);
			beside[4 * i + 1] = columnIndex(x, z + 1);
			beside[4 * i + 2] = columnIndex(x - 1, z);
			beside[4 * i + 3] = columnIndex(x + 1, z);
		}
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

	/** @return where the column is, see {@link #column} */
	long place(int column) {
		return columns[column];
	}

	/**
	 * @param side north, south, west or east, as in Direction.
	 * @return the column there, or one from the other end of the grid
	 */
	int beside(int column, int side) {
		return beside[4 * column + side - 2];
	}

	/** @return which sides of the section see each other, as far as anybody knows */
	long sight(int slot) {
		return state[slot] == UNKNOWN ? OPEN : sight[slot];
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

	/** @return a new box around the blocks of the section */
	AABB box(int slot) {
		return Section.box(x(slot), y(slot), z(slot));
	}

	/** @return whether this column is drawn if the camera is in the other one */
	boolean isInView(int fromX, int fromZ, int x, int z) {
		return ChunkTrackingView.isInViewDistance(fromX, fromZ, distance, x, z);
	}

	interface Replaced {
		void column(int firstSlot, int x, int z);
	}

	/** Assigns every slot to the position it has around this centre and reports the columns that changed. */
	void center(int centerX, int centerZ, Replaced replaced) {
		this.centerX = centerX;
		this.centerZ = centerZ;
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
