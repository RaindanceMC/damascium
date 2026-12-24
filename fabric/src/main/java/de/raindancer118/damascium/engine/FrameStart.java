package de.raindancer118.damascium.engine;

/** From which point of a picture on the card still has enough to do while the processor gets the next one ready. Lemma 36. */
final class FrameStart {
	static final int NONE = -1;
	static final int MOST_MARKS = 32;
	/** Shorter pictures are over before anybody could notice. */
	private static final long LEAST_NANOS = 4_000_000;
	private static final long SLACK_NANOS = 500_000;

	/** For each mark how long the card worked from there to the end of the picture. */
	private final long[] left = new long[MOST_MARKS];
	private int marks;
	/** The longest that the processor needed for a picture lately. */
	private long busy;

	/** @param nanos from the last look at mouse and keyboard until the picture was handed over */
	void prepared(long nanos) {
		// One hiccup is not what the next pictures will be like
		busy = Math.max(Math.min(nanos, 2 * busy + SLACK_NANOS), busy - (busy >> 7));
	}

	void measured(long[] fresh, int count) {
		for (int i = 0; i < count; i++) {
			left[i] = i >= marks || fresh[i] < left[i] ? fresh[i] : left[i] + (fresh[i] - left[i]) / 4;
		}
		marks = count;
	}

	/** @return the last mark after which there is enough time, or {@link #NONE} */
	int mark() {
		if (marks == 0 || left[0] < LEAST_NANOS) {
			return NONE;
		}
		long needed = busy + busy / 4 + SLACK_NANOS;
		for (int i = marks - 1; i >= 0; i--) {
			if (left[i] >= needed) {
				return i;
			}
		}
		return NONE;
	}
}
