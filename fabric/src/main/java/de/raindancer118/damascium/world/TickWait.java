package de.raindancer118.damascium.world;

import java.util.concurrent.locks.LockSupport;

/**
 * Waits for the next tick without looking up ten times per millisecond. Whoever has work for the server wakes it. See docs/proof/world.md,
 * theorem 20.
 */
public final class TickWait {
	/** For work of other mods that nobody announces. */
	public static final long MOST_NANOS = 5_000_000;

	private volatile Thread sleeper;

	/** @param until when the next tick begins, like {@link System#nanoTime()} counts */
	public static void sleep(long until) {
		long left = until - System.nanoTime();
		if (left > 0) {
			LockSupport.parkNanos("waiting for the next tick", Math.min(left, MOST_NANOS));
		}
	}

	/** This thread just looked whether there is work, and wants to know when there is some. */
	public void listen() {
		var self = Thread.currentThread();
		if (sleeper != self) {
			sleeper = self;
		}
	}

	public void wake() {
		LockSupport.unpark(sleeper);
	}
}
