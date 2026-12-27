package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.horizon.Horizon;

/** The land beyond the render distance, if the settings want any. */
final class FarLand {
	/** Said while something is still read, built or saved, which changes nothing in the picture until it is done. */
	private static final String UNFINISHED = ", more to come";

	private FarLand() {}

	/** @return a line about what is drawn of it, or nothing if there is none */
	static String now() {
		return statistics().replace(UNFINISHED, "");
	}

	/** @return whether all of it is there and as fine as it gets */
	static boolean isThere() {
		return !statistics().endsWith(UNFINISHED);
	}

	private static String statistics() {
		return Loader.isLoaded("damascium") && Horizon.current() != null ? Horizon.current().statistics() : "";
	}
}
