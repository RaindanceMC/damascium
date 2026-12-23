package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Nice;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.slf4j.LoggerFactory;

/** Background threads that build meshes. They live as long as the game, worlds come and go. */
final class Workers {
	interface Job {
		void run(Mesher mesher);
	}

	/** Leaves room for the render thread, the integrated server and the driver. */
	static final int THREADS = Integer.getInteger("damascium.threads", Math.max(1, Runtime.getRuntime().availableProcessors() / 2 + 1));
	private static final LinkedBlockingDeque<Job> JOBS = new LinkedBlockingDeque<>();
	private static final ConcurrentLinkedQueue<Job> SPARE = new ConcurrentLinkedQueue<>();
	private static final Semaphore SPARE_THREAD = new Semaphore(1);
	/** Needs a running game, tests do without. */
	static Supplier<Mesher> mesher = Mesher::new;
	/** After so many milliseconds without a job, a thread lets go of its mesher, which has grown to a few MB. */
	static int patience = 20_000;
	private static boolean started;

	private Workers() {
	}

	static void submit(Job job) {
		start();
		JOBS.add(job);
	}

	/** For short jobs that others depend on. */
	static void submitFirst(Job job) {
		start();
		JOBS.addFirst(job);
	}

	/** For what nobody waits for. A single thread, more of them cost frames while flying. */
	static void submitSpare(Job job) {
		SPARE.add(job);
		if (SPARE_THREAD.tryAcquire()) {
			submit(Workers::workOnSpare);
		}
	}

	/** Does one and gets in line again, so everything urgent goes first. */
	private static void workOnSpare(Mesher mesher) {
		var job = SPARE.poll();
		if (job != null) {
			try {
				job.run(mesher);
			} finally {
				submit(Workers::workOnSpare);
			}
			return;
		}
		SPARE_THREAD.release();
		// Whoever added one since the look into the queue did not get a thread for it
		if (!SPARE.isEmpty() && SPARE_THREAD.tryAcquire()) {
			submit(Workers::workOnSpare);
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
		Nice.stepBack();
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
