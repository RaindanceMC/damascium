package de.raindancer118.damascium.batch;

import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

/** Sorts quads from far to near, those at the same distance in the order they came: docs/PROOF.md, lemma 26. Only on the render thread. */
final class DepthSort {
	/** Below that, clearing the counters takes longer than comparing. */
	private static final int FEW = 256;
	private static final int BITS = 11;
	private static final int DIGITS = 1 << BITS;
	private static final int[] STARTS = new int[3 * DIGITS];
	private static long[] ranks = new long[1024];
	private static long[] spare = new long[1024];

	private DepthSort() {
	}

	/** So many quads come now. Each has to be {@link #put}. */
	static void begin(int count) {
		if (ranks.length < count) {
			ranks = new long[Math.max(count, 2 * ranks.length)];
			spare = new long[ranks.length];
		}
	}

	static void put(int quad, float distance) {
		ranks[quad] = (long) of(distance) << 32 | quad;
	}

	/** @return the smaller, the larger the distance is for Float.compare */
	static int of(float distance) {
		int bits = Float.floatToIntBits(distance);
		return ~(bits ^ bits >> 31 & Integer.MAX_VALUE);
	}

	/** Writes the indices of two triangles per quad. */
	static void write(int count, long to, boolean isWide) {
		var sorted = sorted(count);
		for (int i = 0; i < count; i++) {
			int first = 4 * (int) sorted[i];
			if (isWide) {
				wide(to + 24L * i, first);
			} else {
				narrow(to + 12L * i, first);
			}
		}
	}

	private static long[] sorted(int count) {
		if (count < FEW) {
			Arrays.sort(ranks, 0, count);
			return ranks;
		}
		Arrays.fill(STARTS, 0);
		for (int i = 0; i < count; i++) {
			for (int digit = 0; digit < 3; digit++) {
				STARTS[digit * DIGITS + digit(ranks[i], digit)]++;
			}
		}
		var from = ranks;
		var to = spare;
		for (int digit = 0; digit < 3; digit++) {
			int base = digit * DIGITS;
			if (STARTS[base + digit(from[0], digit)] == count) {
				continue;
			}
			int start = 0;
			for (int i = base; i < base + DIGITS; i++) {
				int size = STARTS[i];
				STARTS[i] = start;
				start += size;
			}
			for (int i = 0; i < count; i++) {
				long rank = from[i];
				to[STARTS[base + digit(rank, digit)]++] = rank;
			}
			var filled = to;
			to = from;
			from = filled;
		}
		return from;
	}

	/** Of the rank without its sign, so that the bits are in the order of the numbers. */
	private static int digit(long rank, int digit) {
		return (int) ((rank ^ Long.MIN_VALUE) >>> 32 + digit * BITS) & DIGITS - 1;
	}

	private static void wide(long to, int first) {
		MemoryUtil.memPutInt(to, first);
		MemoryUtil.memPutInt(to + 4, first + 1);
		MemoryUtil.memPutInt(to + 8, first + 2);
		MemoryUtil.memPutInt(to + 12, first + 2);
		MemoryUtil.memPutInt(to + 16, first + 3);
		MemoryUtil.memPutInt(to + 20, first);
	}

	private static void narrow(long to, int first) {
		MemoryUtil.memPutShort(to, (short) first);
		MemoryUtil.memPutShort(to + 2, (short) (first + 1));
		MemoryUtil.memPutShort(to + 4, (short) (first + 2));
		MemoryUtil.memPutShort(to + 6, (short) (first + 2));
		MemoryUtil.memPutShort(to + 8, (short) (first + 3));
		MemoryUtil.memPutShort(to + 10, (short) first);
	}
}
