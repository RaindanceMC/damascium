package de.raindancer118.damascium.horizon;

/**
 * Cells with the same look on top of each other, in one number: where they begin and end above the floor of the world, the block, how much
 * the ones around them darken their top, how light it is right above them unless something solid is there, what lies on them, and whether
 * they are {@link Substance#CLEAR}.
 */
final class Run {
	static final int MOST_HEIGHT = 4095;
	/** Enough for the numbers of all block states, also with many mods. */
	static final int MOST_LOOKS = 1 << 21;
	static final int MOST_SHADE = 7;
	static final int MOST_COVERS = 127;

	private static final int TOP = 12;
	private static final int LOOK = 24;
	private static final int SHADE = 45;
	private static final int LIGHT = 48;
	private static final int COVER = 56;
	/** The sign, so clear ones are negative. */
	private static final long CLEAR = Long.MIN_VALUE;

	private Run() {}

	/**
	 * @param shade from 0 for a top with nothing around it up to {@link #MOST_SHADE} for one at the bottom of a shaft
	 * @param cover what lies on it, 0 for nothing. See {@link Substances#cover}
	 */
	static long of(int bottom, int top, int look, int shade, int light, int cover, boolean isClear) {
		return bottom | (long) top << TOP | (long) look << LOOK | (long) shade << SHADE | (long) light << LIGHT | (long) cover << COVER
				| (isClear ? CLEAR : 0);
	}

	static int bottom(long run) {
		return (int) run & MOST_HEIGHT;
	}

	/** @return the first cell above it */
	static int top(long run) {
		return (int) (run >>> TOP) & MOST_HEIGHT;
	}

	static int look(long run) {
		return (int) (run >>> LOOK) & MOST_LOOKS - 1;
	}

	static int shade(long run) {
		return (int) (run >>> SHADE) & MOST_SHADE;
	}

	/** @return as Minecraft's shaders get it: light of blocks in the lower four bits, that of the sky in the others */
	static int light(long run) {
		return (int) (run >>> LIGHT) & 0xFF;
	}

	static int cover(long run) {
		return (int) (run >>> COVER) & MOST_COVERS;
	}

	static boolean isClear(long run) {
		return run < 0;
	}

	static long withBottom(long run, int bottom) {
		return run & ~MOST_HEIGHT | bottom;
	}

	/** @return whether both have the same look and nothing lies in between, so that they are one */
	static boolean belongTogether(long upper, long lower) {
		return bottom(upper) == top(lower) && look(upper) == look(lower) && cover(lower) == 0 && isClear(upper) == isClear(lower);
	}
}
