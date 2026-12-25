package de.raindancer118.damascium.ground;

import java.util.Arrays;

/** The outline of a single tree, seen from its trunk, as fine and as coarse as somebody may want to draw it. */
public final class TreeShape {
	/** In blocks from the trunk. What grows farther away is cut off. */
	public static final int REACH = 6;
	/** Of the levels that there are, with cells of four blocks. */
	public static final int COARSEST = 2;
	/** A cell may begin so many blocks before the outermost ones and still contain one. */
	private static final int BEFORE = REACH + (1 << COARSEST) - 1;
	private static final int SIDE = BEFORE + REACH + 1;

	/** Takes the blocks of a tree. Heights begin at 0 on the ground. */
	static final class Builder {
		private final int[] bottoms = new int[SIDE * SIDE];
		private final int[] tops = new int[SIDE * SIDE];
		private final boolean[] trunks = new boolean[SIDE * SIDE];

		Builder() {
			Arrays.fill(bottoms, Integer.MAX_VALUE);
		}

		Builder leaf(int x, int y, int z) {
			if (y >= 0 && isInReach(x, z)) {
				int i = index(x, z);
				bottoms[i] = Math.min(bottoms[i], y);
				tops[i] = Math.max(tops[i], y + 1);
			}
			return this;
		}

		Builder log(int x, int y, int z) {
			if (y == 0 && isInReach(x, z)) {
				trunks[index(x, z)] = true;
			}
			return this;
		}

		private static boolean isInReach(int x, int z) {
			return Math.max(Math.abs(x), Math.abs(z)) <= REACH;
		}

		TreeShape build() {
			return new TreeShape(bottoms, tops, trunks);
		}
	}

	/** For each level and column. Without leaves the top is 0. */
	private final int[][] bottoms = new int[COARSEST + 1][];
	private final int[][] tops = new int[COARSEST + 1][];
	private final boolean[][] trunks = new boolean[COARSEST + 1][];
	private final int height;
	private final float radius;

	private TreeShape(int[] bottoms, int[] tops, boolean[] trunks) {
		this.bottoms[0] = bottoms;
		this.tops[0] = tops;
		this.trunks[0] = trunks;
		for (int level = 1; level <= COARSEST; level++) {
			merge(level);
		}
		height = Arrays.stream(tops).max().getAsInt();
		radius = (float) Math.sqrt(Arrays.stream(tops).filter(top -> top > 0).count() / Math.PI);
	}

	private void merge(int level) {
		int step = 1 << level - 1;
		var merged = new Builder();
		for (int i = 0; i < SIDE * SIDE; i++) {
			for (int part = 0; part < 4; part++) {
				int x = i % SIDE + part % 2 * step;
				int z = i / SIDE + part / 2 * step;
				if (x < SIDE && z < SIDE) {
					int from = z * SIDE + x;
					merged.bottoms[i] = Math.min(merged.bottoms[i], bottoms[level - 1][from]);
					merged.tops[i] = Math.max(merged.tops[i], tops[level - 1][from]);
					merged.trunks[i] |= trunks[level - 1][from];
				}
			}
		}
		bottoms[level] = merged.bottoms;
		tops[level] = merged.tops;
		trunks[level] = merged.trunks;
	}

	private static int index(int x, int z) {
		return (z + BEFORE) * SIDE + x + BEFORE;
	}

	private static boolean isInside(int x, int z) {
		return x >= -BEFORE && x <= REACH && z >= -BEFORE && z <= REACH;
	}

	/**
	 * @param x where the cell begins, in blocks from the trunk
	 * @return the end of the leaves above the ground, in blocks, or 0 if there are none
	 */
	public int top(int level, int x, int z) {
		return isInside(x, z) ? tops[level][index(x, z)] : 0;
	}

	/** @return where they begin. Only if there are any */
	public int bottom(int level, int x, int z) {
		return bottoms[level][index(x, z)];
	}

	/** @return whether the trunk stands in this cell */
	public boolean hasTrunk(int level, int x, int z) {
		return isInside(x, z) && trunks[level][index(x, z)];
	}

	public int height() {
		return height;
	}

	/** @return of a circle that covers as much ground */
	public float radius() {
		return radius;
	}
}
