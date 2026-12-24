package de.raindancer118.damascium.sending;

import net.minecraft.world.phys.Vec3;

/** Which entities a player cannot see, no matter how far those can be seen. docs/proof/sending.md, theorem 3. */
public final class TrackingRange {
	private TrackingRange() {
	}

	/** @param chunks how far the player sees */
	public static boolean isTooFar(Vec3 way, int chunks) {
		double far = chunks * 16;
		return way.x * way.x + way.z * way.z > far * far;
	}
}
