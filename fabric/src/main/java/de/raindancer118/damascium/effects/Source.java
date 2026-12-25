package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;

/** One effect: something that puts particles into the world. */
interface Source {
	boolean isOn(Settings settings);

	/** @return the kinds of places it wants to know, as bits of {@link Site} */
	default int sites() {
		return 0;
	}

	/** One tick, only while it is on. */
	void tick(Here here);
}
