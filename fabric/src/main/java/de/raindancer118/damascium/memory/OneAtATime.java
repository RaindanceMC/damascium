package de.raindancer118.damascium.memory;

import net.minecraft.util.ThreadingDetector;

/**
 * Guards the 80,000 lists of blocks and biomes against two threads at once. Minecraft gives each of them a semaphore and a lock, 190 bytes
 * that only matter when two threads collide. Here a number in the list itself says whether somebody is using it. Only on a collision
 * Minecraft's own detector takes over, in the state that it would be in by now. The idea is FerriteCore's (MIT). Theorem 8 of
 * docs/proof/start.md.
 */
public final class OneAtATime {
	/** Something that only one thread may use at a time. Implemented by {@code PalettedContainer}. */
	public interface Guarded {
		/** @return {@link #FREE}, {@link #TAKEN} or {@link #ASK_DETECTOR} */
		int damascium$state();

		/** @return false if the state was not the expected one. Then it stays what it is. */
		boolean damascium$compareAndSetState(int expected, int next);

		/** @return null before the first collision */
		ThreadingDetector damascium$detector();

		void damascium$setDetector(ThreadingDetector detector);
	}

	public static final int FREE = 0;
	public static final int TAKEN = 1;
	/** There was a collision, and Minecraft's detector is in charge from then on. */
	public static final int ASK_DETECTOR = 2;

	private OneAtATime() {}

	public static void acquire(Guarded guarded) {
		if (!guarded.damascium$compareAndSetState(FREE, TAKEN)) {
			detector(guarded).checkAndLock();
		}
	}

	public static void release(Guarded guarded) {
		if (!guarded.damascium$compareAndSetState(TAKEN, FREE)) {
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
					// On behalf of the thread that is in there. The detector does not care which one that is.
					detector.checkAndLock();
				}
				guarded.damascium$setDetector(detector);
				if (guarded.damascium$compareAndSetState(state, ASK_DETECTOR)) {
					return detector;
				}
			}
		}
	}
}
