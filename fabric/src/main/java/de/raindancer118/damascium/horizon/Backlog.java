package de.raindancer118.damascium.horizon;

/**
 * Watches how many chunks a world has in memory. While the game is paused it still makes new ones, but does not put any away. Within minutes
 * they would fill all the memory there is.
 */
final class Backlog {
	/** About 300 MB. */
	static final int MOST = 4096;
	/** So many chunks were there when the game was paused. */
	private int before;

	/** @return whether nobody should ask for more chunks until the game goes on */
	boolean isFull(boolean isPaused, int loaded) {
		if (!isPaused) {
			before = loaded;
		}
		return loaded - before > MOST;
	}
}
