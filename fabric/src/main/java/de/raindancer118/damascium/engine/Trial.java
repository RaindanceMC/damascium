package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * Picks between two ways to the same picture. Which one is faster depends on the graphics card, the shader pack and the place.
 * So now and then a frame is timed, and once the time does not fit any more the other way gets a few frames.
 */
final class Trial {
	/** This many frames are enough for a median. */
	private static final int SAMPLES = 5;
	/** Every so many frames one is timed while nothing is in question. */
	private static final int GLANCE = 8;
	/** After so many frames the question comes up again, whatever the times say. */
	static final int TRUST = 600;

	private final long[] times = new long[SAMPLES];
	private int count;
	private boolean best;
	/** The other way is being tried. */
	private boolean trying;
	/** What the better way took when it won, 0 until then. */
	private long usual;
	private int frames;
	/** A place where times jump but the answer stays is asked about less and less. */
	private int patience;

	/** @return whether this frame should go the second way */
	boolean second() {
		return best != trying;
	}

	/** Once per frame. @return whether to find out how long it takes */
	boolean wantsTime() {
		return ++frames % GLANCE == 0 || trying || usual == 0;
	}

	/** May be told some frames late. */
	void took(boolean second, long nanos) {
		if (second != (best != trying)) {
			return;
		}
		times[count++] = nanos;
		if (count < SAMPLES) {
			return;
		}
		count = 0;
		Arrays.sort(times);
		long median = times[SAMPLES / 2];
		if (trying) {
			trying = false;
			frames = 0;
			boolean better = median < usual;
			patience = better ? 0 : Math.min(2 * patience + SAMPLES * GLANCE, TRUST / 2);
			if (better) {
				best = !best;
				usual = median;
			}
		} else if (usual == 0 || frames >= TRUST || frames >= patience && Math.abs(median - usual) > usual / 4) {
			usual = median;
			trying = true;
		}
	}
}
