package de.raindancer118.damascium.engine;

import net.minecraft.util.Mth;

/**
 * How far the wind bends plants and leaves in this picture, and how far it can bend them at most. The waves themselves are in sway.glsl,
 * {@link #bent} and {@link #trembling} are the same in Java. See docs/proof/atmosphere.md, lemma 1.
 */
final class Swaying {
	/** Behind that nothing moves, in blocks. */
	static final float FARTHEST = 96;
	/** So many blocks the top of a plant goes at 100 % on a calm day, and a leaf. */
	private static final float PLANT = 0.14F;
	private static final float LEAF = 0.1F;
	private static final float IN_RAIN = 0.5F;
	private static final float IN_THUNDER = 0.5F;
	/** In radians per second: gusts, plants, their tips, leaves. */
	private static final double[] SPEEDS = {-0.45, 1.9, 3.7, 2.6};
	private static final double TURN = 2 * Math.PI;
	private static final double PER_BLOCK = TURN / 1024;
	/** A pause is not made up for afterwards. */
	private static final double LONGEST_STEP_SECONDS = 0.25;

	/** The most that {@link #bent} and {@link #trembling} can be. */
	static final float MOST_BENT = 1.031F;
	static final float MOST_TREMBLING = 0.769F;
	/** The tip of a plant of two blocks goes that much farther than that of one. */
	private static final float TALL = 1.5F;
	/** By how much {@link #trembling} can change from one block to the next, in each direction. */
	static final float STEEPEST_TREMBLING = 0.63F;

	private final double[] phases = new double[SPEEDS.length];
	private final float[] shown = new float[SPEEDS.length];
	private double seconds;
	private long last;
	private float plants;
	private float leaves;

	void advance(float strength, float rain, float thunder, boolean isPaused) {
		long now = System.nanoTime();
		double step = isPaused ? 0 : Math.min((now - last) / 1e9, LONGEST_STEP_SECONDS);
		last = now;
		seconds += step;
		float wind = 1 + IN_RAIN * rain + IN_THUNDER * thunder;
		plants = PLANT * strength * wind;
		leaves = LEAF * strength * wind;
		for (int i = 0; i < SPEEDS.length; i++) {
			phases[i] = Mth.positiveModulo(phases[i] + SPEEDS[i] * step * wind, TURN);
			shown[i] = (float) phases[i];
		}
	}

	/** For how long the game has not been paused. */
	double seconds() {
		return seconds;
	}

	/** Where each of the waves is, in radians. */
	float[] phases() {
		return shown;
	}

	/** @return how far the top of a plant goes, in blocks */
	float plants() {
		return plants;
	}

	float leaves() {
		return leaves;
	}

	/** @param kinds what there is, one bit for each number in {@link KindMap} */
	float reach(int kinds) {
		return Math.max(hasPlants(kinds) ? plants * MOST_BENT * TALL : 0, hasLeaves(kinds) ? leaves * MOST_TREMBLING : 0);
	}

	/** @param kinds like in {@link #reach} */
	float tilt(int kinds) {
		return tilt(Math.max(hasPlants(kinds) ? plants * MOST_BENT : 0, hasLeaves(kinds) ? leaves * STEEPEST_TREMBLING : 0));
	}

	private static boolean hasPlants(int kinds) {
		return (kinds & (1 << KindMap.PLANT | 1 << KindMap.UPPER_HALF)) != 0;
	}

	private static boolean hasLeaves(int kinds) {
		return (kinds & 1 << KindMap.LEAVES) != 0;
	}

	/**
	 * @param change by how much two corners one block apart may move differently, along each axis
	 * @return how much of the normal of a face along the grid may lie beside its axis, per part along it
	 */
	static float tilt(float change) {
		// Fading out at the far end adds a little
		float most = 1.1F * change;
		float along = 1 - 2 * most - 2 * most * most;
		return along < 0.1F ? 1E6F : (most + 2 * most * most) / along;
	}

	private static double gust(double x, double z, double[] phases) {
		return 0.7 + 0.3 * Math.sin((14 * x + 9 * z) * PER_BLOCK + phases[0]);
	}

	/** Where the top of a plant goes, as a share of the most. */
	static double[] bent(double x, double z, double[] phases) {
		double swing = 0.35 + 0.65 * Math.sin((91 * x + 67 * z) * PER_BLOCK + phases[1]);
		double flutter = 0.25 * Math.sin((-157 * x + 211 * z) * PER_BLOCK + phases[2]);
		double gust = gust(x, z, phases);
		return new double[] {gust * (0.8 * swing - 0.6 * flutter), gust * (0.6 * swing + 0.8 * flutter)};
	}

	/** Where a leaf goes, as a share of the most. */
	static double[] trembling(double x, double y, double z, double[] phases) {
		double half = 0.5 * gust(x, z, phases);
		return new double[] {half * Math.sin((171 * x + 133 * y + 97 * z) * PER_BLOCK + phases[3]),
			half * 0.6 * Math.sin((-121 * x + 189 * y + 143 * z) * PER_BLOCK + phases[2]),
			half * Math.sin((109 * x - 151 * y + 178 * z) * PER_BLOCK + phases[1])};
	}
}
