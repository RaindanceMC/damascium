package de.raindancer118.damascium.engine;

import java.util.BitSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Hands out ranges of one big buffer. Neighbouring free ranges are merged, the best fitting one is used. Where the buffer gets its memory
 * page by page, whatever is empty can do without. See docs/PROOF.md, lemma 30.
 */
final class Arena {
	private record Free(int length, int start) implements Comparable<Free> {
		@Override
		public int compareTo(Free other) {
			return length != other.length ? Integer.compare(length, other.length) : Integer.compare(start, other.start);
		}
	}

	/** Something to do for a range of quads. */
	interface Ranges {
		void accept(int start, int length);
	}

	private static final int LEAST_QUADS = 1 << 20;
	/** A gigabyte, which {@link VideoMemory} allows without asking. */
	private static final int MOST_AT_FIRST = 1 << 24;
	/** Eight megabytes. Where nothing has to be copied, this is how much comes at once. */
	private static final int STEP = 1 << 17;
	/** Memory goes back in such parts. Whatever there is for a quad, from four bytes on, they are whole pages of it. */
	private static final int PART = 1 << 14;

	private final TreeMap<Integer, Integer> byStart = new TreeMap<>();
	private final TreeSet<Free> byLength = new TreeSet<>();
	/** The parts that have no memory now, all of them free. */
	private final BitSet vacant = new BitSet();
	private int capacity;
	private int used;

	Arena(int capacity) {
		this.capacity = capacity;
		put(0, capacity);
	}

	/**
	 * @param wanted how many quads there will probably be
	 * @param inPlace whether nothing has to be copied to grow
	 * @param most what shaders can reach
	 */
	static Arena of(float wanted, boolean inPlace, int most) {
		return new Arena(first(wanted, inPlace, most));
	}

	/** @return the capacity to start with, see {@link #of} */
	static int first(float wanted, boolean inPlace, int most) {
		return Quads.whole((int) Math.min(Math.clamp(wanted, inPlace ? STEP : LEAST_QUADS, MOST_AT_FIRST), most));
	}

	/**
	 * @param inPlace whether nothing has to be copied. Small steps are cheap then and waste less
	 * @return the next capacity, with room for that many more as long as the limit allows it
	 */
	static int grown(int capacity, int count, boolean inPlace, int most) {
		return Math.min(Quads.whole(capacity + Math.max(inPlace ? step(capacity) : capacity / 2, count)), most);
	}

	private static int step(int quads) {
		return Math.max(quads / 32, STEP);
	}

	/**
	 * @return the capacity that is enough for now: an eighth of a step behind the last range, or the present one if that would hardly save
	 * anything
	 */
	int enough() {
		var last = byStart.lastEntry();
		if (last == null || last.getKey() + last.getValue() < capacity) {
			return capacity;
		}
		int end = last.getKey();
		return last.getValue() > step(end) / 4 ? Quads.whole(end + step(end) / 8) : capacity;
	}

	/** @param newCapacity from {@link #enough} */
	void shrink(int newCapacity) {
		if (newCapacity < capacity) {
			var last = byStart.lastEntry();
			int start = last.getKey();
			remove(start, last.getValue());
			put(start, newCapacity - start);
			capacity = newCapacity;
			// Whoever grows again gets memory for these
			int end = Math.ceilDiv(newCapacity, PART);
			vacant.clear(end, Math.max(end, vacant.length()));
		}
	}

	/** @return whether more than an eighth of the memory is empty */
	boolean isSparse() {
		return spare() > Math.max(used / 8, 2 * STEP);
	}

	private int spare() {
		return capacity - used - vacant();
	}

	/**
	 * If it {@link #isSparse}, gives back whole parts of the memory, wherever they are, until about a 16th is empty.
	 * @param gone gets what needs no memory until {@link #settle} asks for it
	 */
	void vacate(Ranges gone) {
		if (!isSparse()) {
			return;
		}
		int parts = (spare() - used / 16) / PART;
		for (var free : byLength.descendingSet()) {
			if (free.length < PART) {
				return;
			}
			int end = (free.start + free.length) / PART;
			for (int from = vacant.nextClearBit(Math.ceilDiv(free.start, PART)); from < end; from = vacant.nextClearBit(from)) {
				if (parts == 0) {
					return;
				}
				int next = vacant.nextSetBit(from);
				int to = Math.min(from + parts, next < 0 ? end : Math.min(next, end));
				vacant.set(from, to);
				parts -= to - from;
				gone.accept(from * PART, (to - from) * PART);
			}
		}
	}

	/** @return whether a part of this range has no memory */
	boolean isVacant(int start, int length) {
		int part = vacant.nextSetBit(start / PART);
		return part >= 0 && part < Math.ceilDiv(start + length, PART);
	}

	/** @param back gets what needs its memory again, before anybody writes to that range */
	void settle(int start, int length, Ranges back) {
		int end = Math.ceilDiv(start + length, PART);
		for (int from = vacant.nextSetBit(start / PART); from >= 0 && from < end; from = vacant.nextSetBit(from)) {
			int to = Math.min(vacant.nextClearBit(from), end);
			vacant.clear(from, to);
			back.accept(from * PART, Math.min(to * PART, capacity) - from * PART);
		}
	}

	/** @return the start of the range, with all of its memory if there is one like that, or -1 if no free range is long enough */
	int take(int length) {
		int full = takeBefore(capacity, length);
		if (full >= 0) {
			return full;
		}
		var fit = byLength.ceiling(new Free(length, -1));
		return fit == null ? -1 : take(fit, length);
	}

	private int take(Free fit, int length) {
		remove(fit.start, fit.length);
		if (fit.length > length) {
			put(fit.start + length, fit.length - length);
		}
		used += length;
		return fit.start;
	}

	/** @return the start of a range before this place that is long enough and has all of its memory, or -1 */
	int takeBefore(int limit, int length) {
		for (var free : byLength.tailSet(new Free(length, -1))) {
			if (free.start < limit && !isVacant(free.start, length)) {
				return take(free, length);
			}
		}
		return -1;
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

	/** @return how many have no memory */
	int vacant() {
		return vacant.cardinality() * PART;
	}
}
