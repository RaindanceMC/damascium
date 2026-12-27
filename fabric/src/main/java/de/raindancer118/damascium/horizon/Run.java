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
	/** Also the most for {@link #drop}. */
	static final int MOST_SHADE = 7;
	static final int MOST_COVERS = 127;
	/** The look of solid blocks with solid ones all around. Otherwise it is the number of air, which has no runs. */
	static final int BURIED = 0;

	/** The least light from the sky. */
	static final int FAINT = 1 << 4;

	private static final int TOP = 12;
	private static final int LOOK = 24;
	private static final int DETAIL = 45;
	private static final int DETAIL_BITS = 3;
	private static final int LIGHT = 48;
	private static final int COVER = 56;
	/** The sign, so clear ones are negative. */
	private static final long CLEAR = Long.MIN_VALUE;

	private Run() {}

	/**
	 * @param detail {@link #shade} of a solid one, {@link #drop} of a clear one
	 * @param cover what lies on it, 0 for nothing. See {@link Substances#cover}
	 */
	static long of(int bottom, int top, int look, int detail, int light, int cover, boolean isClear) {
		return bottom | (long) top << TOP | (long) look << LOOK | (long) detail << DETAIL | (long) light << LIGHT | (long) cover << COVER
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

	/** @return from 0 for a top with nothing around it up to {@link #MOST_SHADE} for one at the bottom of a shaft. Clear ones have none */
	static int shade(long run) {
		return isClear(run) ? 0 : detail(run);
	}

	/**
	 * @return how far the surface of a clear one lies below the top of its last cell, in steps of {@link #dropStep}. Otherwise seas would
	 * rise with every level
	 */
	static int drop(long run) {
		return isClear(run) ? detail(run) : 0;
	}

	/** @return in blocks, so that no drop is more than {@link #MOST_SHADE} */
	static int dropStep(int level) {
		return 1 << Math.max(0, level - DETAIL_BITS);
	}

	static int detail(long run) {
		return (int) (run >>> DETAIL) & MOST_SHADE;
	}

	/**
	 * @return as Minecraft's shaders get it: light of blocks in the lower four bits, that of the sky in the others, which is never 0 if any
	 * of the gap above sees the sky
	 */
	static int light(long run) {
		return (int) (run >>> LIGHT) & 0xFF;
	}

	/** @return the light so many blocks deep in water, if it is that much at its bottom */
	static int inWater(long water, int blocks, int atBottom) {
		return Math.max((light(water) >> 4) - blocks, atBottom >> 4) << 4 | atBottom & 0xF;
	}

	/** @return the light for a plant, in steps of four. Otherwise kelp would be another one at each depth */
	static int lightOfPlant(int light) {
		return evened(light >> 4) << 4 | evened(light & 0xF);
	}

	private static int evened(int light) {
		return light % 15 == 0 ? light : light & 12 | 2;
	}

	/** @return whether no light from the sky gets into the gap above it, if there is one */
	static boolean isDark(long run) {
		return light(run) < FAINT;
	}

	static int cover(long run) {
		return (int) (run >>> COVER) & MOST_COVERS;
	}

	static boolean isClear(long run) {
		return run < 0;
	}

	/** @return whether light gets to the top of a run from what is above it, 0 for nothing */
	static boolean isOpen(long above, long run) {
		return above == 0 || isClear(above) || bottom(above) > top(run);
	}

	/** @return whether both are solid and nothing lies in between */
	static boolean isSolidBelow(long upper, long lower) {
		return bottom(upper) == top(lower) && !isClear(upper) && !isClear(lower);
	}

	/** @return the same with only one cell, at this height */
	static long at(long run, int bottom) {
		return run & ~(MOST_HEIGHT | (long) MOST_HEIGHT << TOP) | bottom | (long) (bottom + 1) << TOP;
	}

	/** @return the same one without its look and what lies on it */
	static long plain(long run) {
		return run & ~((long) (MOST_LOOKS - 1) << LOOK | (long) MOST_COVERS << COVER);
	}

	static long withBottom(long run, int bottom) {
		return run & ~MOST_HEIGHT | bottom;
	}

	/** @return whether the lower one goes on below the upper one in every respect */
	static boolean areAlike(long upper, long lower) {
		return bottom(upper) == top(lower) && (upper ^ lower) >>> LOOK == 0;
	}

	/** @return whether both have the same look and nothing lies in between, so that they are one */
	static boolean belongTogether(long upper, long lower) {
		return bottom(upper) == top(lower) && look(upper) == look(lower) && cover(lower) == 0 && isClear(upper) == isClear(lower);
	}
}
