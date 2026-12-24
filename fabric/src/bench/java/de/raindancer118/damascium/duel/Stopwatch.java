package de.raindancer118.damascium.duel;

/** How long the work after a rebuild took. */
final class Stopwatch {
	/** Grass spreads and water flows all the time. What comes after a break that long has nothing to do with the work. */
	private static final long BREAK_NANOS = 100_000_000;

	private long started;
	private long lastBusy;
	private boolean done;

	void start(long now) {
		started = now;
		lastBusy = now;
		done = false;
	}

	void frame(long now, boolean busy) {
		if (busy && !done) {
			lastBusy = now;
		}
		done |= now - lastBusy >= BREAK_NANOS;
	}

	double seconds() {
		return (lastBusy - started) / 1e9;
	}
}
