package de.raindancer118.damascium.world;

/** Questions about the few blocks around an entity. */
public final class SurroundingBlocks {
	private SurroundingBlocks() {
	}

	/**
	 * At the end of each move Minecraft looks for fire and lava around the entity, to find out whether it may stop burning.
	 *
	 * @param ticks for how long it still burns, or below zero how much fire it can still take
	 * @param best what it can take when it has not touched fire for a while
	 * @return false if nothing happens, whatever is found
	 */
	public static boolean asksForFire(boolean wasOnFire, int ticks, int best) {
		return wasOnFire || ticks <= 0 && ticks != -best;
	}
}
