package de.raindancer118.damascium.engine;

import java.util.Arrays;
import java.util.function.IntPredicate;

/** Which sections in reach are waiting for the workers, near first. Only looks through all of them after something changed. */
final class Backlog {
	private int[] slots = {};
	private int count;
	private boolean stale = true;

	/** More may be waiting now, or in another order. */
	void changed() {
		stale = true;
	}

	/**
	 * @param all      everything in reach, near first
	 * @param isWaiting asked before a visit and after it
	 * @param visitor  returns whether to go on
	 * @return whether all of them had a visit
	 */
	boolean each(int[] all, IntPredicate isWaiting, IntPredicate visitor) {
		if (stale) {
			stale = false;
			slots = Arrays.copyOf(slots, Math.max(slots.length, all.length));
			count = 0;
			for (int slot : all) {
				if (isWaiting.test(slot)) {
					slots[count++] = slot;
				}
			}
		}
		int kept = 0;
		boolean more = true;
		int next = 0;
		while (more && next < count) {
			int slot = slots[next++];
			if (isWaiting.test(slot)) {
				more = visitor.test(slot);
				if (isWaiting.test(slot)) {
					slots[kept++] = slot;
				}
			}
		}
		System.arraycopy(slots, next, slots, kept, count - next);
		count -= next - kept;
		return more;
	}

	int size() {
		return count;
	}
}
