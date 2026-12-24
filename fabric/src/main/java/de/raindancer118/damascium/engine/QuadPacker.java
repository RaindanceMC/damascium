package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * Lines up the quads of a section for the graphics card, one group after the other.
 *
 * <p>Quads of one side go front to back. Whoever sees them at all looks against their side, so outer planes cover inner ones
 * from everywhere. Leaves profit the most: what lies behind them does not get shaded in vain.
 *
 * <p>The card handles blocks of 32 quads in any order. Quads that lie on top of each other, like the parts of one model, have to
 * be in the same one to keep theirs.
 */
final class QuadPacker {
	/** Quads per group beyond this would not fit the 16 bit counters on the graphics card. */
	static final int MOST = 0xFFFF;

	int[] quads = {};
	/** The smallest and the largest corner of each quad, see {@link Quads#low}. */
	int[] boxes = {};
	/** One {@link Mark} per quad, if there are any. */
	int[] marks = {};
	/** How many quads there are so far, with gaps. */
	int length;
	/** Quads on each plane, and then where the next one of it goes. All zero in between. */
	private final char[] next = new char[MOST + 1];
	private char[] planes = new char[64];
	private char[] planeOf = new char[256];
	private int[] order = new int[256];

	/**
	 * Starts from scratch.
	 * @param most how many quads come at most, without gaps
	 */
	void start(int most, boolean marked) {
		length = 0;
		// Every gap is shorter than what follows it
		if (boxes.length < 4 * most) {
			quads = new int[2 * most * Quads.INTS];
			boxes = new int[4 * most];
		}
		if (marked && marks.length < 2 * most) {
			marks = new int[2 * most];
		}
	}

	/** Adds quads as they are. They get no boxes. */
	void add(int[] from, int[] fromMarks, int count) {
		System.arraycopy(from, 0, quads, length * Quads.INTS, count * Quads.INTS);
		if (fromMarks != null) {
			System.arraycopy(fromMarks, 0, marks, length, count);
		}
		length += count;
	}

	/**
	 * Adds a group of quads that face the same side.
	 * @return how many it takes with its gaps
	 */
	int add(int[] from, int[] fromBoxes, int[] fromMarks, int count, int side) {
		int start = length;
		int[] order = outerFirst(from, count, side);
		int done = 0;
		while (done < count) {
			int border = done + Quads.BLOCK - (length & Quads.BLOCK - 1);
			if (border >= count || !samePlace(from, order, border - 1, border, side)) {
				int end = Math.min(border, count);
				copy(from, fromBoxes, fromMarks, order, done, end);
				done = end;
				continue;
			}
			int first = border - 1;
			while (first > done && samePlace(from, order, first - 1, first, side)) {
				first--;
			}
			int end = border + 1;
			while (end < count && samePlace(from, order, end - 1, end, side)) {
				end++;
			}
			copy(from, fromBoxes, fromMarks, order, done, first);
			int gap = border - first;
			if (end - first <= Quads.BLOCK && length - start + gap + count - first <= MOST) {
				leave(gap);
			}
			copy(from, fromBoxes, fromMarks, order, first, end);
			done = end;
		}
		return length - start;
	}

	/** Leaves room for quads that do not exist. */
	private void leave(int gap) {
		Arrays.fill(quads, length * Quads.INTS, (length + gap) * Quads.INTS, 0);
		for (; gap > 0; gap--) {
			boxes[2 * length] = 1;
			boxes[2 * length + 1] = 0;
			length++;
		}
	}

	private void copy(int[] from, int[] fromBoxes, int[] fromMarks, int[] order, int start, int end) {
		while (start < end) {
			int first = order == null ? start : order[start];
			int next = start + 1;
			while (next < end && (order == null || order[next] == first + next - start)) {
				next++;
			}
			int count = next - start;
			System.arraycopy(from, first * Quads.INTS, quads, length * Quads.INTS, count * Quads.INTS);
			System.arraycopy(fromBoxes, 2 * first, boxes, 2 * length, 2 * count);
			if (fromMarks != null) {
				System.arraycopy(fromMarks, first, marks, length, count);
			}
			length += count;
			start = next;
		}
	}

	/** @return the quads by index, null to keep them as they are. Only good until the next call */
	private int[] outerFirst(int[] from, int count, int side) {
		if (side == Quads.ANY || count < 2) {
			return null;
		}
		if (planeOf.length < count) {
			planeOf = new char[Math.max(count, 2 * planeOf.length)];
			order = new int[planeOf.length];
		}
		int inverted = side > Quads.ANY ? 0xFFFF : 0;
		int kinds = 0;
		boolean sorted = true;
		char last = 0;
		for (int i = 0; i < count; i++) {
			char plane = (char) (Quads.plane(from, i * Quads.INTS, side) ^ inverted);
			sorted &= plane >= last;
			last = plane;
			planeOf[i] = plane;
			if (next[plane]++ == 0) {
				if (kinds == planes.length) {
					planes = Arrays.copyOf(planes, 2 * kinds);
				}
				planes[kinds++] = plane;
			}
		}
		if (!sorted) {
			Arrays.sort(planes, 0, kinds);
			char start = 0;
			for (int i = 0; i < kinds; i++) {
				char size = next[planes[i]];
				next[planes[i]] = start;
				start += size;
			}
			for (int i = 0; i < count; i++) {
				order[next[planeOf[i]]++] = i;
			}
		}
		for (int i = 0; i < kinds; i++) {
			next[planes[i]] = 0;
		}
		return sorted ? null : order;
	}

	private static boolean samePlace(int[] quads, int[] order, int one, int other, int side) {
		return Quads.samePlace(quads, (order == null ? one : order[one]) * Quads.INTS, (order == null ? other : order[other]) * Quads.INTS,
				side);
	}
}
