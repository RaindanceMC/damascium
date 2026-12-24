package de.raindancer118.damascium.engine;

/**
 * For work that is only there to save time: rests for some frames if it took too long, because Java has not translated it yet for example.
 */
final class Backoff {
	private static final int FRAMES = 8;

	private final long most;
	private int left;

	/** @param most nanoseconds it may take */
	Backoff(long most) {
		this.most = most;
	}

	/** Asked once per frame. */
	boolean isOver() {
		if (left == 0) {
			return true;
		}
		left--;
		return false;
	}

	void took(long nanos) {
		left = nanos > most ? FRAMES : 0;
	}
}
