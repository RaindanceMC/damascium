package de.raindancer118.damascium.engine;

/**
 * The dark edge around the picture fades away in the sun, but Minecraft goes on drawing it over every pixel. See docs/PROOF.md, lemma 17.
 */
public final class Vignette {
	public static boolean on = true;

	/** Just under half a step of a colour with 8 bits. */
	private static final float LEAST = 0.499F / 255;

	private Vignette() {}

	/** @param strength red, green, blue */
	public static boolean isSeen(float[] strength) {
		return !on || strength[0] > LEAST || strength[1] > LEAST || strength[2] > LEAST;
	}
}
