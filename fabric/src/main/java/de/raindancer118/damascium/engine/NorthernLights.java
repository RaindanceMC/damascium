package de.raindancer118.damascium.engine;

import net.minecraft.util.RandomSource;

/** In which nights there are northern lights, and how strong they are. The picture of them is painted by night.fsh. */
final class NorthernLights {
	private static final int TICKS_PER_DAY = 24000;
	/** So many nights of ten have them. */
	private static final float NIGHTS = 0.6F;
	/** How fast they come when the player walks into the cold, per picture. */
	private static final float SOONER = 0.01F;

	private float cold;

	/** The night belongs to the day before it. */
	static long day(long ticks) {
		return Math.floorDiv(ticks, TICKS_PER_DAY);
	}

	/**
	 * Once per picture.
	 *
	 * @param isThere whether the player is in a place that has them
	 * @return how strong they are
	 */
	float next(long day, boolean isThere) {
		float wanted = isThere ? 1 : 0;
		cold = Math.abs(wanted - cold) < SOONER ? wanted : cold + (wanted - cold) * SOONER;
		return cold * strength(day);
	}

	/** @return how strong they are where it is cold, the same for everybody in a world. Most nights have some */
	static float strength(long day) {
		var random = RandomSource.create(day * 341873128712L);
		return random.nextFloat() < NIGHTS ? 0.65F + 0.6F * random.nextFloat() : 0;
	}
}
