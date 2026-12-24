package de.raindancer118.damascium.world;

import net.minecraft.util.ThreadingDetector;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/**
 * The numbers of {@link LegacyRandomSource}, computed without touching the generator, whose state is atomic and slow to write. Whoever
 * draws this way starts with the state of the generator and hands it the new one at the end with {@link #advance}.
 */
final class LegacyRandom {
	private static final long MULTIPLIER = 25214903917L;
	private static final long INCREMENT = 11;
	private static final long MASK = (1L << 48) - 1;

	/** What the generator would have as its state by now. */
	long state;

	LegacyRandom(long state) {
		this.state = state;
	}

	/** Like {@link LegacyRandomSource#nextInt(int)}. */
	int nextInt(int bound) {
		if ((bound & bound - 1) == 0) {
			return (int) ((long) bound * nextBits() >> 31);
		}
		while (true) {
			int bits = nextBits();
			int result = bits % bound;
			if (bits - result + (bound - 1) >= 0) {
				return result;
			}
		}
	}

	private int nextBits() {
		state = state * MULTIPLIER + INCREMENT & MASK;
		return (int) (state >> 17);
	}

	/** Moves the generator on, unless another thread has used it since {@code before} was read. Then it fails like Minecraft does. */
	static void advance(LegacyRandomSource random, long before, long after) {
		if (!random.seed.compareAndSet(before, after)) {
			throw ThreadingDetector.makeThreadingException("LegacyRandomSource", null);
		}
	}
}
