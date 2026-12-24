package de.raindancer118.damascium.batch;

import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

/**
 * Sorts quads from far to near, and those at the same distance in the order in which they came. Few quads are compared, many go through a
 * radix sort. Only for the render thread. Lemma 26 of docs/PROOF.md.
 */
final class DepthSort {
	/** Below that, clearing the counters takes longer than comparing. */
	private static final int MIN_RADIX_COUNT = 256;
	/** Three digits of 11 bits cover the 32 bits of a rank. */
	private static final int DIGITS = 3;
	private static final int DIGIT_BITS = 11;
	private static final int DIGIT_VALUES = 1 << DIGIT_BITS;
	/** For each digit and value first how many entries have it, then where the next one goes. */
	private static final int[] STARTS = new int[DIGITS * DIGIT_VALUES];
	/** The rank of a quad in the upper half, its number in the lower one. */
	private static long[] entries = new long[1024];
	private static long[] spare = new long[1024];

	private DepthSort() {}

	/** Makes room for this many quads. Each has to be {@link #put}. */
	static void begin(int count) {
		if (entries.length < count) {
			entries = new long[Math.max(count, 2 * entries.length)];
			spare = new long[entries.length];
		}
	}

	static void put(int quad, float distance) {
		entries[quad] = (long) rankOf(distance) << 32 | quad;
	}

	/** @return a number that is the smaller, the larger the distance is for {@link Float#compare} */
	static int rankOf(float distance) {
		int bits = Float.floatToIntBits(distance);
		return ~(bits ^ bits >> 31 & Integer.MAX_VALUE);
	}

	/**
	 * Writes the indices of two triangles per quad.
	 *
	 * @param isWide whether an index has four bytes, and not two
	 */
	static void write(int count, long to, boolean isWide) {
		var sorted = sort(count);
		for (int i = 0; i < count; i++) {
			int first = 4 * (int) sorted[i];
			if (isWide) {
				writeInts(to + 24L * i, first);
			} else {
				writeShorts(to + 12L * i, first);
			}
		}
	}

	private static long[] sort(int count) {
		if (count < MIN_RADIX_COUNT) {
			Arrays.sort(entries, 0, count);
			return entries;
		}
		countDigits(count);
		var from = entries;
		var to = spare;
		for (int digit = 0; digit < DIGITS; digit++) {
			int base = digit * DIGIT_VALUES;
			// Nothing to do if all have the same digit
			if (STARTS[base + digit(from[0], digit)] == count) {
				continue;
			}
			int start = 0;
			for (int i = base; i < base + DIGIT_VALUES; i++) {
				int size = STARTS[i];
				STARTS[i] = start;
				start += size;
			}
			for (int i = 0; i < count; i++) {
				long entry = from[i];
				to[STARTS[base + digit(entry, digit)]++] = entry;
			}
			var filled = to;
			to = from;
			from = filled;
		}
		return from;
	}

	private static void countDigits(int count) {
		Arrays.fill(STARTS, 0);
		for (int i = 0; i < count; i++) {
			for (int digit = 0; digit < DIGITS; digit++) {
				STARTS[digit * DIGIT_VALUES + digit(entries[i], digit)]++;
			}
		}
	}

	/** @return a digit of the rank with its sign turned around, so that the bits are in the order of the numbers */
	private static int digit(long entry, int digit) {
		return (int) ((entry ^ Long.MIN_VALUE) >>> 32 + digit * DIGIT_BITS) & DIGIT_VALUES - 1;
	}

	private static void writeInts(long to, int first) {
		MemoryUtil.memPutInt(to, first);
		MemoryUtil.memPutInt(to + 4, first + 1);
		MemoryUtil.memPutInt(to + 8, first + 2);
		MemoryUtil.memPutInt(to + 12, first + 2);
		MemoryUtil.memPutInt(to + 16, first + 3);
		MemoryUtil.memPutInt(to + 20, first);
	}

	private static void writeShorts(long to, int first) {
		MemoryUtil.memPutShort(to, (short) first);
		MemoryUtil.memPutShort(to + 2, (short) (first + 1));
		MemoryUtil.memPutShort(to + 4, (short) (first + 2));
		MemoryUtil.memPutShort(to + 6, (short) (first + 2));
		MemoryUtil.memPutShort(to + 8, (short) (first + 3));
		MemoryUtil.memPutShort(to + 10, (short) first);
	}
}
