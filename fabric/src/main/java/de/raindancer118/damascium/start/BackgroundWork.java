package de.raindancer118.damascium.start;

import java.time.Duration;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.LockSupport;

/**
 * Work whose result is hardly ever needed soon, or at all. After a while one thread with the lowest priority does it one by one. As soon as
 * somebody asks for the result, everything that is left goes to those who would have done it in the first place.
 */
public final class BackgroundWork implements Executor {
	private final Queue<Runnable> tasks = new ConcurrentLinkedQueue<>();
	private final Executor many;
	private final String name;
	private final Duration rest;
	private volatile boolean hurried;
	private Thread thread;

	public BackgroundWork(String name, Duration rest, Executor many) {
		this.name = name;
		this.rest = rest;
		this.many = many;
	}

	@Override
	public synchronized void execute(Runnable task) {
		if (hurried) {
			many.execute(task);
			return;
		}
		tasks.add(task);
		if (thread == null) {
			thread = Thread.ofPlatform().name(name).daemon().priority(Thread.MIN_PRIORITY).start(this::work);
		}
	}

	private void work() {
		LockSupport.parkNanos(rest.toNanos());
		while (true) {
			var task = tasks.poll();
			if (task == null) {
				synchronized (this) {
					if (tasks.isEmpty()) {
						thread = null;
						return;
					}
				}
			} else {
				task.run();
			}
		}
	}

	/** Somebody is about to wait for the result. */
	public void hurry() {
		if (hurried) {
			return;
		}
		synchronized (this) {
			hurried = true;
		}
		for (var task = tasks.poll(); task != null; task = tasks.poll()) {
			many.execute(task);
		}
	}
}
