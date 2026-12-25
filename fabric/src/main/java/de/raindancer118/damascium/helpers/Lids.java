package de.raindancer118.damascium.helpers;

import de.raindancer118.damascium.Settings;

/**
 * Lids of chests and shulker boxes start softly, go a bit too far and come back. Only follows from how far open Minecraft thinks they are,
 * so a lid that turns around halfway never jumps, and a closed one is exactly where it always was.
 */
public final class Lids {
	/** How much of the way they go too far has to do with this number. With 1.1 it is a 22nd, or 4 degrees for a chest. */
	private static final float TOO_FAR = 1.1F;

	private Lids() {}

	/** @param open from 0 to 1, a bit more every tick */
	static float eased(float open) {
		if (open <= 0 || open >= 1) {
			return open;
		}
		float left = open * open * (3 - 2 * open) - 1;
		return 1 + (TOO_FAR + 1) * left * left * left + TOO_FAR * left * left;
	}

	/** For a renderer that shows just how far open it is. */
	public static float of(float open) {
		return Settings.get().smoothLids ? eased(open) : open;
	}

	/** For the renderer of chests, which cubes what is left of the way. */
	public static float ofChest(float open) {
		return Settings.get().smoothLids ? beforeCubing(eased(open)) : open;
	}

	static float beforeCubing(float open) {
		return open <= 0 ? open : 1 - (float) Math.cbrt(1 - open);
	}
}
