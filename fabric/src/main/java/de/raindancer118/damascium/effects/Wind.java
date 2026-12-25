package de.raindancer118.damascium.effects;

/** Blows from one side for a while, in gusts that travel over the land. The same for everything that it moves. */
final class Wind {
	private static final float CALM = 0.35F;
	private static final float RAINY = 0.75F;
	private static final float STORMY = 1.2F;
	/** In blocks per tick, how fast gusts go over the land. */
	private static final float GUST_SPEED = 0.35F;

	private static float time;
	private static float force = CALM;
	/** Which way it goes, of length 1. */
	private static float x = 1;
	private static float z;

	private Wind() {}

	/** @param rain and thunder from 0 to 1 */
	static void tick(long now, float rain, float thunder) {
		// Starts again after some hours, before it gets too large to be exact
		time = now % 1_728_000;
		float wanted = CALM + (RAINY - CALM) * rain + (STORMY - RAINY) * thunder;
		force += (wanted - force) * 0.02F;
		double angle = 2.2 * Math.sin(time * 0.00031) + 0.7 * Math.sin(time * 0.0017 + 1.3);
		x = (float) Math.cos(angle);
		z = (float) Math.sin(angle);
	}

	/** @return how strong it is there, about 0.1 to 2 */
	static float at(double atX, double atZ) {
		float along = (float) (atX * x + atZ * z) - time * GUST_SPEED;
		float across = (float) (atZ * x - atX * z);
		float wave = wave(along * 0.021F + 0.35F * wave(across * 0.013F)) + 0.55F * wave(along * 0.057F + across * 0.019F);
		// Mostly calm, with short strong parts
		float share = Math.max(0, 0.5F + 0.36F * wave);
		return force * (0.35F + 1.55F * share * share);
	}

	/** From -1 to 1, over a length of 1. */
	private static float wave(float turns) {
		float part = turns - (float) Math.floor(turns);
		// Two parabolas look like a sine
		return part < 0.5F ? 16 * part * (0.5F - part) : -16 * (part - 0.5F) * (1 - part);
	}

	static float x() {
		return x;
	}

	static float z() {
		return z;
	}

	/** Without gusts, for what hears of the weather as a whole. */
	static float force() {
		return force;
	}

	static float time() {
		return time;
	}
}
