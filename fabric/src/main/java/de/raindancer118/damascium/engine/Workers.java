package de.raindancer118.damascium.engine;

import com.google.common.util.concurrent.Uninterruptibles;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ThreadPriority;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.slf4j.LoggerFactory;

/** Background threads that build meshes. They live as long as the game, worlds come and go. */
final class Workers {
	interface Job {
		void run(Mesher mesher);
	}

	interface Part {
		void run(Mesher mesher, int index);
	}

	/** Leaves room for the render thread, the integrated server and the driver. */
	private static final int FITTING = Math.max(1, Runtime.getRuntime().availableProcessors() / 2 + 1);
	static final int THREADS = Integer.getInteger("damascium.threads", Settings.get().threads > 0 ? Settings.get().threads : FITTING);
	private static final LinkedBlockingDeque<Job> JOBS = new LinkedBlockingDeque<>();
	private static final ConcurrentLinkedQueue<Job> SPARE = new ConcurrentLinkedQueue<>();
	private static final AtomicInteger SPARE_THREADS = new AtomicInteger();
	private static volatile int mostSpare = 1;
	/** Needs a running game, tests do without. */
	static Supplier<Mesher> mesher = Mesher::new;
	/** After so many milliseconds without a job, a thread lets go of its mesher, which has grown to a few MB. */
	static int patience = 20_000;
	private static boolean started;

	private Workers() {}

	static void submit(Job job) {
		start();
		JOBS.add(job);
	}

	/** For short jobs that others depend on. */
	static void submitFirst(Job job) {
		start();
		JOBS.addFirst(job);
	}

	/** For what nobody waits for. */
	static void submitSpare(Job job) {
		SPARE.add(job);
		addSpareThread();
	}

	/**
	 * Does all parts before it returns. Workers that have time help, but nothing depends on them.
	 * @param own for the parts that this thread does itself
	 */
	static void runNow(int parts, Mesher own, Part part) {
		var next = new AtomicInteger();
		var left = new CountDownLatch(parts);
		Job job = mesher -> {
			for (int i; (i = next.getAndIncrement()) < parts;) {
				try {
					part.run(mesher, i);
				} finally {
					left.countDown();
				}
			}
		};
		for (int i = 1; i < Math.min(parts, THREADS + 1); i++) {
			submitFirst(job);
		}
		job.run(own);
		Uninterruptibles.awaitUninterruptibly(left);
	}

	/** @param threads how many may do what nobody waits for, at least one. More of them cost frames while flying. */
	static void allowSpare(int threads) {
		mostSpare = threads;
	}

	private static void addSpareThread() {
		int most = mostSpare;
		if (SPARE_THREADS.getAndUpdate(count -> count < most ? count + 1 : count) < most) {
			submit(Workers::workOnSpare);
		}
	}

	/** Does one and gets in line again, so everything urgent goes first. */
	private static void workOnSpare(Mesher mesher) {
		var job = SPARE_THREADS.get() <= mostSpare ? SPARE.poll() : null;
		if (job != null) {
			try {
				job.run(mesher);
			} finally {
				submit(Workers::workOnSpare);
			}
			return;
		}
		SPARE_THREADS.decrementAndGet();
		// Whoever added one since the look into the queue may not have got a thread for it, and too many may have left at once
		if (!SPARE.isEmpty()) {
			addSpareThread();
		}
	}

	private static void start() {
		if (!started) {
			started = true;
			for (int i = 0; i < THREADS; i++) {
				var thread = new Thread(Workers::work, "Damascium worker " + i);
				thread.setDaemon(true);
				thread.setPriority(Thread.NORM_PRIORITY - 2);
				thread.start();
			}
		}
	}

	private static void work() {
		ThreadPriority.stepBack();
		Mesher own = null;
		while (true) {
			try {
				var job = own == null ? JOBS.take() : JOBS.poll(patience, TimeUnit.MILLISECONDS);
				if (job == null) {
					own = null;
					continue;
				}
				if (own == null) {
					own = mesher.get();
				}
				job.run(own);
			} catch (InterruptedException stop) {
				return;
			} catch (Throwable failure) {
				LoggerFactory.getLogger("Damascium").error("A background job failed", failure);
			}
		}
	}
}
