package de.raindancer118.damascium.ui;

/** Glows while something is being worked on and cools down afterwards. */
final class Heat {
	private static final float COOLING_SECONDS = 0.45F;
	private long since = Long.MIN_VALUE;

	void strike() {
		since = System.nanoTime();
	}

	/** 1 while hot, then down to 0 */
	float now() {
		if (since == Long.MIN_VALUE) {
			return 0;
		}
		float heat = (float) Math.exp(-(System.nanoTime() - since) / 1e9 / COOLING_SECONDS);
		return heat < 0.01F ? 0 : heat;
	}
}
