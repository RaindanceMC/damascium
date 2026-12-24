package de.raindancer118.damascium.duel;

import net.minecraft.client.Minecraft;

/**
 * -Dduel.latepack=3: for the first three seconds in a world its shader pack is not ready yet, as if the graphics driver had to compile it.
 * The chunks arrive meanwhile.
 */
public final class LatePack {
	private static final long NANOS = Integer.getInteger("duel.latepack", 0) * 1_000_000_000L;
	private static long joinedAt;

	private LatePack() {}

	public static boolean isHeldBack() {
		if (NANOS == 0 || Minecraft.getInstance().level == null) {
			return false;
		}
		if (joinedAt == 0) {
			joinedAt = System.nanoTime();
		}
		return System.nanoTime() - joinedAt < NANOS;
	}
}
