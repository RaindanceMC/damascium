package de.raindancer118.damascium.shading;

import java.util.Arrays;

/**
 * Decides when numbers have been standing still for long enough to be written into programs, and whether they still are the ones in there.
 */
final class StableValues {
	/** In nanoseconds. A shower or a potion takes a few seconds to set in. */
	static final long LONG_ENOUGH = 5_000_000_000L;

	private final float[] now;
	/** What the programs have in them, null for nothing. */
	private float[] written;
	/** Since when the numbers have been the same. */
	private long since;

	StableValues(int count) {
		now = new float[count];
		Arrays.fill(now, Float.NaN);
	}

	/** @param time some of {@link System#nanoTime}, likewise for {@link #wantsOthers} */
	void next(float[] numbers, long time) {
		if (!Arrays.equals(now, numbers)) {
			System.arraycopy(numbers, 0, now, 0, now.length);
			since = time;
		}
	}

	/** Whether they are exactly those from the last {@link #write}. */
	boolean fits() {
		return written != null && Arrays.equals(now, written);
	}

	/** Whether it is time for programs with the numbers as they are now. */
	boolean wantsOthers(long time) {
		return !fits() && time - since >= LONG_ENOUGH;
	}

	/** The programs get the numbers as they are now. */
	void write() {
		written = now.clone();
	}
}
