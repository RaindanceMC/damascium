package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * A walk from section to section that remembers through which sides each one was entered. A section comes up again if it gets another
 * entrance after it had its turn. Can be used again and again, and only cleans up what it has touched.
 */
final class SectionWalk {
	/** One bit per side. */
	private final byte[] entered;
	/** The entrances that were known when the section had its turn. */
	private final byte[] followed;
	private int[] queue = new int[256];
	private int head;
	private int tail;
	private int[] again = new int[256];
	private int againCount;

	SectionWalk(int slots) {
		entered = new byte[slots];
		followed = new byte[slots];
	}

	/** @param sides that the way comes in through, one bit for each */
	void enter(int slot, int sides) {
		if ((entered[slot] | sides) == entered[slot]) {
			return;
		}
		if (entered[slot] == 0) {
			followed[slot] = 0;
			queue = withRoom(queue, tail);
			queue[tail++] = slot;
		} else if (entered[slot] == followed[slot]) {
			again = withRoom(again, againCount);
			again[againCount++] = slot;
		}
		entered[slot] |= (byte) sides;
	}

	private static int[] withRoom(int[] list, int count) {
		return count < list.length ? list : Arrays.copyOf(list, 2 * count);
	}

	boolean hasNext() {
		return head < tail || againCount > 0;
	}

	/** @return the slot whose turn it is */
	int next() {
		int slot = head < tail ? queue[head++] : again[--againCount];
		followed[slot] = entered[slot];
		return slot;
	}

	/** @return the sides that the section was entered through so far */
	int entered(int slot) {
		return entered[slot];
	}

	/** Forgets the way, for the next one. */
	void clear() {
		for (int i = 0; i < tail; i++) {
			entered[queue[i]] = 0;
		}
		head = 0;
		tail = 0;
		againCount = 0;
	}
}
