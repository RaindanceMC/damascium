package de.raindancer118.damascium.start;

import java.time.Duration;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.LockSupport;

/**
 * Runs work whose result is hardly ever needed soon, or at all. After a while a single thread with the lowest priority does one task after
 * the other. As soon as somebody asks for the result, everything that is left goes to the threads that Minecraft would have used from the
 * beginning. Theorem 3 of docs/proof/start.md.
 */
public final class BackgroundWork implements Executor {
	private final String name;
	private final Duration delay;
	private final Executor hurriedExecutor;
	private final Queue<Runnable> tasks = new ConcurrentLinkedQueue<>();
	private volatile boolean isHurried;
	/** Null while there is nothing to do. */
	private Thread thread;

	/**
	 * @param name of the slow thread
	 * @param delay how long it waits before it begins
	 * @param hurriedExecutor does the work after {@link #hurry}
	 */
	public BackgroundWork(String name, Duration delay, Executor hurriedExecutor) {
		this.name = name;
		this.delay = delay;
		this.hurriedExecutor = hurriedExecutor;
	}

	@Override
	public synchronized void execute(Runnable task) {
		if (isHurried) {
			hurriedExecutor.execute(task);
			return;
		}
		tasks.add(task);
		if (thread == null) {
			thread = Thread.ofPlatform().name(name).daemon().priority(Thread.MIN_PRIORITY).start(this::work);
		}
	}

	private void work() {
		LockSupport.parkNanos(delay.toNanos());
		while (true) {
			var task = tasks.poll();
			if (task != null) {
				task.run();
			} else if (stopIfDone()) {
				return;
			}
		}
	}

	/** Under the lock, so that no task arrives between the last look and the end of the thread. */
	private synchronized boolean stopIfDone() {
		if (tasks.isEmpty()) {
			thread = null;
			return true;
		}
		return false;
	}

	/** Has to be called before somebody waits for a result. */
	public void hurry() {
		if (isHurried) {
			return;
		}
		synchronized (this) {
			isHurried = true;
		}
		for (var task = tasks.poll(); task != null; task = tasks.poll()) {
			hurriedExecutor.execute(task);
		}
	}
}
