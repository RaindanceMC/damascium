package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongPredicate;
import it.unimi.dsi.fastutil.longs.LongSet;

/** Chunks that have come, until somebody has looked through them. Their light follows after them, and without it they would be black. */
final class Arrivals {
	private final Long2LongLinkedOpenHashMap times = new Long2LongLinkedOpenHashMap();
	private final long wait;

	/** @param wait how long it takes until the light is likely to be there */
	Arrivals(long wait) {
		this.wait = wait;
	}

	void add(long chunk, long now) {
		times.putAndMoveToLast(chunk, now);
	}

	/** @return whether nobody has looked through it yet */
	boolean remove(long chunk) {
		boolean isNew = times.containsKey(chunk);
		times.remove(chunk);
		return isNew;
	}

	/** Hands on every chunk that has waited long enough. Those that are not ready wait once more. */
	void take(long now, LongPredicate isReady, LongConsumer taker) {
		while (!times.isEmpty() && now - times.get(times.firstLongKey()) > wait) {
			long chunk = times.firstLongKey();
			if (isReady.test(chunk)) {
				times.removeFirstLong();
				taker.accept(chunk);
			} else {
				add(chunk, now);
			}
		}
	}

	boolean isEmpty() {
		return times.isEmpty();
	}

	LongSet chunks() {
		return times.keySet();
	}
}
