package de.raindancer118.damascium.horizon;

import net.minecraft.world.level.ChunkPos;

/** Whether the chunks around the player are there. After joining, after a jump and with a slow server far terrain stands in for them. */
final class Surroundings {
	interface Chunks {
		boolean has(int x, int z);
	}

	/** So long after the last one has come all of them are built. */
	private static final long BUILDING_NANOS = 1_000_000_000;

	/** Null before the first look. */
	private ChunkPos place;
	private int radius;
	private boolean isAnyMissing;
	private long lastMissing;

	/**
	 * @param radius in chunks
	 * @return whether all of them can be seen
	 */
	boolean areHere(long now, ChunkPos place, int radius, Chunks chunks) {
		if (isAnyMissing || radius != this.radius || !place.equals(this.place)) {
			boolean isFirst = this.place == null;
			this.place = place;
			this.radius = radius;
			isAnyMissing = isAnyMissing(chunks);
			lastMissing = isAnyMissing || isFirst ? now : lastMissing;
		}
		return !isAnyMissing && now - lastMissing > BUILDING_NANOS;
	}

	private boolean isAnyMissing(Chunks chunks) {
		for (int z = -radius; z <= radius; z++) {
			for (int x = -radius; x <= radius; x++) {
				if (x * x + z * z <= radius * radius && !chunks.has(place.x + x, place.z + z)) {
					return true;
				}
			}
		}
		return false;
	}
}
