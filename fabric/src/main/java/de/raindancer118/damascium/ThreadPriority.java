package de.raindancer118.damascium;

import com.sun.jna.Function;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Threads for work in the background leave the first turn to those that draw and tick, which only shows if there are not enough cores
 * for everybody. Java ignores its own priorities on Linux, so the system has to be asked there.
 */
public final class ThreadPriority {
	private static final Logger LOGGER = LoggerFactory.getLogger("Damascium");
	/** They get a third of what the others get then. */
	private static final int STEP = Integer.getInteger("damascium.nice", 5);
	static final boolean POSSIBLE = STEP > 0 && System.getProperty("os.name").equals("Linux");

	/** One of Minecraft's own, which cannot say what it does first. */
	private static final class Helper extends ForkJoinWorkerThread {
		/** @param original never starts */
		Helper(ForkJoinPool pool, ForkJoinWorkerThread original) {
			super(pool);
			setName(original.getName());
			setPriority(original.getPriority());
			setContextClassLoader(original.getContextClassLoader());
		}

		@Override
		protected void onStart() {
			super.onStart();
			stepBack();
		}

		@Override
		protected void onTermination(Throwable failure) {
			if (failure != null) {
				LOGGER.warn("{} died", getName(), failure);
			}
			super.onTermination(failure);
		}
	}

	private ThreadPriority() {
	}

	public static ForkJoinPool.ForkJoinWorkerThreadFactory helpers(ForkJoinPool.ForkJoinWorkerThreadFactory original) {
		return POSSIBLE ? pool -> new Helper(pool, original.newThread(pool)) : original;
	}

	/** Only for the calling thread, and for good. */
	public static void stepBack() {
		if (POSSIBLE) {
			try {
				Function.getFunction("c", "nice").invokeInt(new Object[] {STEP});
			} catch (LinkageError missing) {
				LOGGER.debug("Threads cannot step back here", missing);
			}
		}
	}
}
