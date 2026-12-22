package de.raindancer118.damascium.memory;

/** The pool of the models that are being baked right now. It goes with the end of the baking, so nothing outlives the models. */
public final class Baking {
	private static final ThreadLocal<QuadPool> POOL = new ThreadLocal<>();

	private Baking() {
	}

	/** Null while nothing is baked on this thread. */
	public static QuadPool pool() {
		return POOL.get();
	}

	public static void with(QuadPool pool, Runnable baking) {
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
