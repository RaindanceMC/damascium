package de.raindancer118.damascium.world;

import java.util.Queue;

/** Whoever is in a queue when it starts gets one turn, and those who line up again wait for the next time. */
public final class SingleRound {
	private int left = -1;

	/** @return the next one, or null if everybody had a turn */
	public <T> T next(Queue<T> queue) {
		if (left < 0) {
			left = queue.size();
		}
		return left-- > 0 ? queue.poll() : null;
	}
}
