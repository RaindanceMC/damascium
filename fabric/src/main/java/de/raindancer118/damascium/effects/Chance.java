package de.raindancer118.damascium.effects;

/** Random numbers that are cheap, and never those of the world: what happens there may not depend on what somebody looks at. */
final class Chance {
	private static long state = System.nanoTime() | 1;

	private Chance() {}

	/** For tests. */
	static void seed(long seed) {
		state = seed | 1;
	}

	private static long next() {
		state ^= state << 13;
		state ^= state >>> 7;
		state ^= state << 17;
		return state;
	}

	/** @return from 0 to 1, which is not included */
	static float share() {
		return (next() >>> 40) * 0x1p-24F;
	}

	/** @return from -size to size */
	static float around(float size) {
		return (2 * share() - 1) * size;
	}

	static float between(float least, float most) {
		return least + share() * (most - least);
	}

	/** @return from 0 to count - 1 */
	static int below(int count) {
		return (int) ((next() >>> 33) * count >>> 31);
	}

	static boolean happens(float probability) {
		return share() < probability;
	}

	/** @return how often something happens now that happens so many times on average, which may be less than once */
	static int times(float average) {
		int sure = (int) average;
		return sure + (happens(average - sure) ? 1 : 0);
	}
}
