package de.raindancer118.damascium.world;

/** Decides which questions about the few blocks around an entity can be left out. */
public final class SurroundingBlocks {
	private SurroundingBlocks() {}

	/**
	 * At the end of each move Minecraft looks for fire and lava around the entity, to find out whether it may stop burning. Lemma "fire" of
	 * docs/proof/world.md.
	 *
	 * @param remainingFireTicks for how long it still burns, or below zero how much fire it can still take
	 * @param immuneTicks how much it can take when it has not touched fire for a while
	 * @return false if nothing happens, whatever is found
	 */
	public static boolean needsFireCheck(boolean wasOnFire, int remainingFireTicks, int immuneTicks) {
		return wasOnFire || remainingFireTicks <= 0 && remainingFireTicks != -immuneTicks;
	}
}
