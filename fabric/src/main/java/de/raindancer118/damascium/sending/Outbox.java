package de.raindancer118.damascium.sending;

import java.util.Arrays;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Collects the tasks that a connection has for its event loop and hands over many at once, because each handover may wake the loop. Theorem
 * 1 of docs/proof/sending.md.
 */
public final class Outbox {
	/** Many tasks for one handover. If one fails, the others run nevertheless. */
	private record TaskGroup(Runnable[] tasks) implements Runnable {
		@Override
		public void run() {
			for (var task : tasks) {
				try {
					task.run();
				} catch (Throwable problem) {
					// The event loop does the same: one broken task must not stop those after it
					LOG.warn("A task raised an exception. Task: {}", task, problem);
				}
			}
		}
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** So many tasks do not wait for a flush. */
	private static final int MAX_TASKS = 64;
	private static final int INITIAL_CAPACITY = 16;

	private Runnable[] tasks = new Runnable[INITIAL_CAPACITY];
	private int count;

	/** @param now whether the task may not wait. Then all tasks before it go along. */
	public synchronized void add(Executor loop, Runnable task, boolean now) {
		if (now && count == 0) {
			loop.execute(task);
			return;
		}
		if (count == tasks.length) {
			tasks = Arrays.copyOf(tasks, 2 * count);
		}
		tasks[count++] = task;
		if (now || count == MAX_TASKS) {
			submit(loop);
		}
	}

	/** Hands over everything that still waits. */
	public synchronized void submit(Executor loop) {
		if (count > 0) {
			var group = new TaskGroup(Arrays.copyOf(tasks, count));
			Arrays.fill(tasks, 0, count, null);
			count = 0;
			loop.execute(group);
		}
	}
}
