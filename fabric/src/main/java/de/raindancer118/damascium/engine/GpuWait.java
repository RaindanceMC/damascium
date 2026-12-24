package de.raindancer118.damascium.engine;

/** How long to sleep until it is worth looking again whether the card is done. Lemma 37. */
final class GpuWait {
	static final long SHORTEST_NANOS = 50_000;
	static final long LONGEST_NANOS = 999_999;

	/** How long the next wait will at least take, going by the last ones. */
	private long expected;

	/** Whether it is over before a nap would be. */
	boolean isShort() {
		return expected < 6 * SHORTEST_NANOS;
	}

	int next(long waited) {
		return (int) Math.clamp((expected - waited) / 4, SHORTEST_NANOS, LONGEST_NANOS);
	}

	void over(long waited) {
		expected = Math.min(waited, expected + (waited - expected) / 8);
	}
}
