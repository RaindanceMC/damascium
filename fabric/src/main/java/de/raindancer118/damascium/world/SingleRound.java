package de.raindancer118.damascium.world;

import java.util.Queue;

/**
 * Takes everything out of a queue that is in there at the beginning, but nothing that is added meanwhile. Chunks that cannot be unloaded
 * yet line up again at the end, and without this Minecraft would ask them again until the tick has no time left. Theorem 11 of
 * docs/proof/world.md.
 */
public final class SingleRound {
	/** Negative before the first call. */
	private int remaining = -1;

	/** @return the next element, or null if everything that was there at the first call has been taken */
	public <T> T poll(Queue<T> queue) {
		if (remaining < 0) {
			remaining = queue.size();
		}
		return remaining-- > 0 ? queue.poll() : null;
	}
}
