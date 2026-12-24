package de.raindancer118.damascium.world;

import java.util.concurrent.locks.LockSupport;

/**
 * Lets the server thread sleep until the next tick begins or somebody has work for it. Minecraft looks for work ten times per millisecond
 * instead. Theorem 20 of docs/proof/world.md.
 */
public final class TickWait {
	/** Work of other mods that nobody announces is found after this time at the latest. */
	public static final long MAX_SLEEP_NANOS = 5_000_000;

	private volatile Thread waiter;

	/** @param nanoTime when the next tick begins, on the clock of {@link System#nanoTime()} */
	public static void sleepUntil(long nanoTime) {
		long left = nanoTime - System.nanoTime();
		if (left > 0) {
			LockSupport.parkNanos("waiting for the next tick", Math.min(left, MAX_SLEEP_NANOS));
		}
	}

	/** Has to be called by a thread that looks for work, before it looks. From then on {@link #wake} wakes it. */
	public void registerWaiter() {
		var current = Thread.currentThread();
		// Reading a volatile field is cheap, writing it is not
		if (waiter != current) {
			waiter = current;
		}
	}

	public void wake() {
		LockSupport.unpark(waiter);
	}
}
