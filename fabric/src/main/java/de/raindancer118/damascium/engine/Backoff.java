package de.raindancer118.damascium.engine;

/**
 * For work that is only there to save time: rests for some frames if it took too long, because Java has not translated it yet for example.
 */
final class Backoff {
	private static final int PAUSE_FRAMES = 8;

	private final long limit;
	private int framesLeft;

	/** @param limit nanoseconds it may take */
	Backoff(long limit) {
		this.limit = limit;
	}

	/** Asked once per frame. */
	boolean isOver() {
		if (framesLeft == 0) {
			return true;
		}
		framesLeft--;
		return false;
	}

	void took(long nanos) {
		framesLeft = nanos > limit ? PAUSE_FRAMES : 0;
	}
}
