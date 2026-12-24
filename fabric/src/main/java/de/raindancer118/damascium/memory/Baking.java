package de.raindancer118.damascium.memory;

/**
 * Knows the {@link QuadPool} of the models that are being baked on this thread. The pool goes with the end of the baking, so it keeps
 * nothing alive that no model uses.
 */
public final class Baking {
	private static final ThreadLocal<QuadPool> POOL = new ThreadLocal<>();

	private Baking() {}

	/** @return null while nothing is baked on this thread */
	public static QuadPool pool() {
		return POOL.get();
	}

	public static void runWith(QuadPool pool, Runnable baking) {
		var before = POOL.get();
		POOL.set(pool);
		try {
			baking.run();
		} finally {
			if (before == null) {
				POOL.remove();
			} else {
				POOL.set(before);
			}
		}
	}
}
