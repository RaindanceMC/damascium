package de.raindancer118.damascium.memory;

import net.minecraft.util.ThreadingDetector;

/**
 * Minecraft guards each of the 80,000 lists of blocks and biomes with a semaphore and a lock, 190 bytes that only ever matter when two
 * threads
 * collide. Here a number in the list itself says whether somebody is at it. Only if that is not as expected, Minecraft's own detector takes
 * over,
 * in the state it would be in by now. The idea is FerriteCore's (MIT). docs/proof/start.md, theorem 8.
 */
public final class OneAtATime {
	public static final int FREE = 0;
	public static final int TAKEN = 1;
	public static final int ASK_DETECTOR = 2;

	private OneAtATime() {}

	/** Something only one thread may use at a time. */
	public interface Guarded {
		int damascium$state();

		/** Compares and sets like an atomic number. */
		boolean damascium$state(int expected, int next);

		ThreadingDetector damascium$detector();

		void damascium$detector(ThreadingDetector detector);
	}

	public static void acquire(Guarded guarded) {
		if (!guarded.damascium$state(FREE, TAKEN)) {
			detector(guarded).checkAndLock();
		}
	}

	public static void release(Guarded guarded) {
		if (!guarded.damascium$state(TAKEN, FREE)) {
			detector(guarded).checkAndUnlock();
		}
	}

	private static ThreadingDetector detector(Guarded guarded) {
		synchronized (OneAtATime.class) {
			while (true) {
				int state = guarded.damascium$state();
				if (state == ASK_DETECTOR) {
					return guarded.damascium$detector();
				}
				var detector = new ThreadingDetector("PalettedContainer");
				if (state == TAKEN) {
					// In the name of the one who has it, it does not matter to the detector who that is
					detector.checkAndLock();
				}
				guarded.damascium$detector(detector);
				if (guarded.damascium$state(state, ASK_DETECTOR)) {
					return detector;
				}
			}
		}
	}
}
