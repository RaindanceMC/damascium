package de.raindancer118.damascium.horizon;

import java.util.concurrent.TimeUnit;

/**
 * By how much distant land is coarser than the player wants it, because other programs need the graphics card as well. Once a card is full,
 * its driver moves things to and fro for every picture, and that takes longer than anything else.
 */
final class Frugality {
	/** This much of the card stays free. */
	private static final long SPARE = 256L << 20;
	/** Cells of 1.5 times the size. The memory shrinks by the square of that. */
	private static final double STEP = 1.5;
	private static final int MOST_STEPS = 4;
	/** Until the coarser land is there and the memory of the finer one is free. */
	private static final long PAUSE = TimeUnit.SECONDS.toNanos(4);
	/** Whoever has started a program probably does not end it right away. */
	private static final long PATIENCE = TimeUnit.SECONDS.toNanos(30);

	private int steps;
	private long changed;

	Frugality(long now) {
		changed = now - PAUSE;
	}

	double factor() {
		return Math.pow(STEP, steps);
	}

	/**
	 * @param free bytes on the card
	 * @param taken by distant land
	 * @return whether the factor is another one now
	 */
	boolean look(long now, long free, long taken) {
		long since = now - changed;
		if (free < SPARE) {
			return since >= PAUSE && steps < MOST_STEPS && step(1, now);
		}
		double more = taken * (STEP * STEP - 1);
		return steps > 0 && since >= PATIENCE && free - more >= 2 * SPARE && step(-1, now);
	}

	private boolean step(int by, long now) {
		steps += by;
		changed = now;
		return true;
	}
}
