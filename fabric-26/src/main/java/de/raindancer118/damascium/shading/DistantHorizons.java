package de.raindancer118.damascium.shading;

/**
 * Only on 1.21.1 a pack can draw what the mod Distant Horizons has. Here that stays away while a pack is on, and {@link Distance} tells the
 * player so.
 */
final class DistantHorizons {
	private DistantHorizons() {}

	static boolean isKnown() {
		return false;
	}

	static boolean isDrawing() {
		return false;
	}

	static float near(float partialTick) {
		return 0;
	}

	static int chunks() {
		return 0;
	}

	static void start(DistantTerrain terrain) {}

	static void stop() {}

	static void beginShadow() {}

	static void drawShadow(boolean translucent) {}

	static void endShadow() {}
}
