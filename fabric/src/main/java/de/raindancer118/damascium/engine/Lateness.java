package de.raindancer118.damascium.engine;

/**
 * Where the processor needs about as long as the card, one waiting frame is not enough: whenever the next one takes a little longer, the
 * card has nothing to do. Lemma 12.
 */
final class Lateness {
	/** A frame that comes too late for the card counts as much as this many that come in time. */
	private static final int LATE = 16;
	private static final int TOO_LATE = 2 * LATE;
	/** How long a second one may wait after that. Twice as long each time it comes back soon, so a single hiccup is over quickly. */
	private static final long LEAST_NANOS = 100_000_000;
	private static final long MOST_NANOS = 1_600_000_000;
	private static final long SOON_NANOS = 1_000_000_000;

	private int late;
	private long relief = LEAST_NANOS;
	private long end = System.nanoTime();
	private boolean isRelieved;

	/** @param idle whether the card was done with everything before it got this frame */
	void frame(boolean idle, long now) {
		late = idle ? late + LATE : Math.max(0, late - 1);
		if (late > TOO_LATE) {
			late = 0;
			relief = now - end > SOON_NANOS ? LEAST_NANOS : Math.min(2 * relief, MOST_NANOS);
			end = now + relief;
		}
		isRelieved = now - end < 0;
	}

	/** @return how many finished frames may wait for the card */
	int waiting() {
		return isRelieved ? 2 : 1;
	}
}
