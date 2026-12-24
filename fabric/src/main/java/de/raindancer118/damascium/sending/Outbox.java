package de.raindancer118.damascium.sending;

import java.util.Arrays;
import java.util.concurrent.Executor;
import org.slf4j.LoggerFactory;

/**
 * What a connection still has to hand to its event loop. Handing over many tasks at once wakes the loop only once: docs/proof/sending.md,
 * theorem 1.
 */
public final class Outbox {
	private static final int MOST = 64;
	private static final int FEW = 16;

	private Runnable[] tasks = new Runnable[FEW];
	private int count;

	private record Group(Runnable[] tasks) implements Runnable {
		@Override
		public void run() {
			for (var task : tasks) {
				try {
					task.run();
				} catch (Throwable problem) {
					// Just like the loop itself does it
					LoggerFactory.getLogger("Damascium").warn("A task raised an exception. Task: {}", task, problem);
				}
			}
		}
	}

	/** @param now if the task may not wait. It takes everything along that came before it */
	public synchronized void add(Executor loop, Runnable task, boolean now) {
		if (now && count == 0) {
			loop.execute(task);
			return;
		}
		if (count == tasks.length) {
			tasks = Arrays.copyOf(tasks, 2 * count);
		}
		tasks[count++] = task;
		if (now || count == MOST) {
			submit(loop);
		}
	}

	public synchronized void submit(Executor loop) {
		if (count > 0) {
			var group = new Group(Arrays.copyOf(tasks, count));
			Arrays.fill(tasks, 0, count, null);
			count = 0;
			loop.execute(group);
		}
	}
}
