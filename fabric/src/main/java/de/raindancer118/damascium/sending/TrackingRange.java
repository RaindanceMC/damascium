package de.raindancer118.damascium.sending;

import net.minecraft.world.phys.Vec3;

/**
 * Finds out that a player cannot see an entity without asking for the range of the entity, which is slow for one with passengers. Theorem 3
 * of docs/proof/sending.md.
 */
public final class TrackingRange {
	private TrackingRange() {}

	/**
	 * @param way from the entity to the player
	 * @param viewDistance how far the player sees, in chunks
	 */
	public static boolean isTooFar(Vec3 way, int viewDistance) {
		double range = viewDistance * 16;
		return way.x * way.x + way.z * way.z > range * range;
	}
}
