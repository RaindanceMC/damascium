package de.raindancer118.damascium.engine;

/**
 * Whether the player is on the way somewhere, so that new chunks arrive all the time. A single jump does not count, and neither does
 * walking.
 */
final class TravelDetector {
	private static final long TRAVELLING = 3_000_000_000L;

	private long last;
	private long before;

	TravelDetector(long now) {
		last = now - TRAVELLING;
		before = last;
	}

	/** The camera came into another chunk. */
	void crossed(long now) {
		before = last;
		last = now;
	}

	boolean isTravelling(long now) {
		return now - before < TRAVELLING;
	}
}
