package de.raindancer118.damascium.engine;

import net.minecraft.world.phys.Vec3;

/** A box around sections, with room for faces that lean out of them. */
final class Extent {
	/** As far as a corner can be stored outside of its section, see {@link Quads}. */
	private static final int LEANING = 8;

	private final int[] low = new int[3];
	private final int[] high = new int[3];

	Extent() {
		clear();
	}

	void clear() {
		for (int axis = 0; axis < 3; axis++) {
			low[axis] = Integer.MAX_VALUE;
			high[axis] = Integer.MIN_VALUE;
		}
	}

	/** @param x where the section begins in blocks, like y and z */
	void add(int x, int y, int z) {
		add(0, x);
		add(1, y);
		add(2, z);
	}

	private void add(int axis, int from) {
		low[axis] = Math.min(low[axis], from - LEANING);
		high[axis] = Math.max(high[axis], from + 16 + LEANING);
	}

	/** @return how far away the farthest corner is, 0 without any section */
	double farthest(Vec3 from) {
		if (low[0] > high[0]) {
			return 0;
		}
		double x = Math.max(from.x - low[0], high[0] - from.x);
		double y = Math.max(from.y - low[1], high[1] - from.y);
		double z = Math.max(from.z - low[2], high[2] - from.z);
		return Math.sqrt(x * x + y * y + z * z);
	}
}
