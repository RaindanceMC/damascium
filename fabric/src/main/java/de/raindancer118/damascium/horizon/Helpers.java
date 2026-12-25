package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.ThreadPriority;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/** Threads that do parts of a larger work. They leave the first turn to the game, and are gone soon after there is nothing left to do. */
final class Helpers implements Executor {
	private static final int PATIENCE_SECONDS = 5;

	private final int count;
	private final ThreadPoolExecutor threads;

	Helpers(int count) {
		this.count = count;
		var numbers = new AtomicInteger();
		threads = new ThreadPoolExecutor(count, count, PATIENCE_SECONDS, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), work -> {
			var thread = new Thread(() -> {
				ThreadPriority.stepBack();
				work.run();
			}, "Damascium horizon helper " + numbers.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		});
		threads.allowCoreThreadTimeOut(true);
	}

	@Override
	public void execute(Runnable work) {
		threads.execute(work);
	}

	/** What is still to do gets done. */
	void close() {
		threads.shutdown();
	}

	/** One and the same work for many things. */
	private static final class Round<T, R> implements Runnable {
		final List<T> things;
		final Function<T, R> work;
		final Object[] results;
		final AtomicInteger next = new AtomicInteger();
		final CountDownLatch left;
		volatile RuntimeException failure;

		Round(List<T> things, Function<T, R> work) {
			this.things = things;
			this.work = work;
			results = new Object[things.size()];
			left = new CountDownLatch(results.length);
		}

		@Override
		public void run() {
			for (int i; (i = next.getAndIncrement()) < results.length;) {
				try {
					results[i] = work.apply(things.get(i));
				} catch (RuntimeException failure) {
					this.failure = failure;
				} finally {
					left.countDown();
				}
			}
		}
	}

	/**
	 * Works on all of these at the same time. The calling thread takes part, so this also comes to an end while everybody else is busy.
	 * @return the results in the same order, some of which may be null
	 */
	@SuppressWarnings("unchecked")
	<T, R> List<R> each(List<T> things, Function<T, R> work) {
		var round = new Round<>(things, work);
		for (int i = Math.min(count, things.size() - 1); i > 0; i--) {
			execute(round);
		}
		round.run();
		boolean isInterrupted = false;
		while (true) {
			try {
				round.left.await();
				break;
			} catch (InterruptedException later) {
				isInterrupted = true;
			}
		}
		if (isInterrupted) {
			Thread.currentThread().interrupt();
		}
		if (round.failure != null) {
			throw round.failure;
		}
		return (List<R>) Arrays.asList(round.results);
	}
}
