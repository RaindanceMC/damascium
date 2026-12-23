package de.raindancer118.damascium.engine;

import java.util.TreeMap;
import java.util.TreeSet;

/** Hands out ranges of one big buffer. Neighbouring free ranges are merged, the best fitting one is used. */
final class Arena {
	private record Free(int length, int start) implements Comparable<Free> {
		@Override
		public int compareTo(Free other) {
			return length != other.length ? Integer.compare(length, other.length) : Integer.compare(start, other.start);
		}
	}

	private static final int LEAST_QUADS = 1 << 20;

	private final TreeMap<Integer, Integer> byStart = new TreeMap<>();
	private final TreeSet<Free> byLength = new TreeSet<>();
	private int capacity;
	private int used;

	Arena(int capacity) {
		this.capacity = capacity;
		put(0, capacity);
	}

	/**
	 * @param wanted how many quads there will probably be
	 * @param most what shaders can reach
	 */
	static Arena of(float wanted, int most) {
		return new Arena(Quads.whole((int) Math.min(Math.max(wanted, LEAST_QUADS), most)));
	}

	/**
	 * @param inPlace whether nothing has to be copied. Small steps are cheap then and waste less
	 * @return the next capacity, with room for that many more as long as the limit allows it
	 */
	static int grown(int capacity, int count, boolean inPlace, int most) {
		return Math.min(Quads.whole(capacity + Math.max(capacity / (inPlace ? 16 : 2), count)), most);
	}

	/** @return the start of the range, or -1 if no free range is long enough */
	int take(int length) {
		var fit = byLength.ceiling(new Free(length, -1));
		if (fit == null) {
			return -1;
		}
		remove(fit.start, fit.length);
		if (fit.length > length) {
			put(fit.start + length, fit.length - length);
		}
		used += length;
		return fit.start;
	}

	void give(int start, int length) {
		used -= length;
		join(start, length);
	}

	void grow(int newCapacity) {
		join(capacity, newCapacity - capacity);
		capacity = newCapacity;
	}

	private void join(int start, int length) {
		var before = byStart.lowerEntry(start);
		if (before != null && before.getKey() + before.getValue() == start) {
			remove(before.getKey(), before.getValue());
			start = before.getKey();
			length += before.getValue();
		}
		var after = byStart.get(start + length);
		if (after != null) {
			remove(start + length, after);
			length += after;
		}
		put(start, length);
	}

	private void put(int start, int length) {
		if (length > 0) {
			byStart.put(start, length);
			byLength.add(new Free(length, start));
		}
	}

	private void remove(int start, int length) {
		byStart.remove(start);
		byLength.remove(new Free(length, start));
	}

	int capacity() {
		return capacity;
	}

	int used() {
		return used;
	}
}
