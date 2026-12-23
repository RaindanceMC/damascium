package de.raindancer118.damascium.world;

/** Lets a search that has seen everything rest for a few ticks. See docs/proof/world.md, theorem 17. */
public final class Pause {
	static final int TICKS = 4;

	private int left;
	private boolean resting;

	/** @return whether the search runs in this tick */
	public boolean begin() {
		resting = left > 0;
		if (resting) {
			left--;
		}
		return !resting;
	}

	/** @param sawAll whether the search got to the end. Otherwise it goes on in the next tick */
	public void end(boolean sawAll) {
		if (!resting && sawAll) {
			left = TICKS;
		}
	}
}
