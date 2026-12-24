package de.raindancer118.damascium.horizon;

import java.util.function.IntBinaryOperator;

/**
 * How a part of a texture looks from so far away that it is a single point. Colors are amounts of light, not the numbers in the picture,
 * and the exponent between them is the one that Minecraft uses for its smaller copies. See docs/proof/horizon.md, 5.
 *
 * @param coverage how much of it is not a hole. If it blends, how much it hides of what is behind it
 */
record TextureMean(float red, float green, float blue, float coverage) {
	private static final double GAMMA = 2.2;
	/** Minecraft leaves out texels below that if a texture has holes. */
	private static final int HOLE = 128;
	private static final int FINENESS = 4095;
	private static final float[] LIGHT = light();
	/** Goes by the root, or the dark ones would have too few steps. */
	private static final byte[] NUMBER = numbers();

	private static float[] light() {
		var all = new float[256];
		for (int i = 0; i < all.length; i++) {
			all[i] = (float) Math.pow(i / 255.0, GAMMA);
		}
		return all;
	}

	private static byte[] numbers() {
		var all = new byte[FINENESS + 1];
		for (int i = 0; i < all.length; i++) {
			all[i] = (byte) Math.round(255 * Math.pow((double) i / FINENESS, 2 / GAMMA));
		}
		return all;
	}

	/** @param number 0 to 255, as in a picture */
	static float light(int number) {
		return LIGHT[number];
	}

	static float light(float brightness) {
		return (float) Math.pow(brightness, GAMMA);
	}

	/** @return the number for an amount of light, the other way round than {@link #light(int)} */
	static int number(float light) {
		return NUMBER[(int) (Math.sqrt(Math.min(1, light)) * FINENESS + 0.5)] & 0xFF;
	}

	/**
	 * @param texels gives the color at x and y, red in the lowest byte and alpha in the highest
	 * @param blends whether alpha says how much of a texel can be seen. Otherwise it is there or not
	 */
	static TextureMean of(IntBinaryOperator texels, int fromX, int fromY, int toX, int toY, boolean blends) {
		double red = 0;
		double green = 0;
		double blue = 0;
		double sum = 0;
		for (int y = fromY; y < toY; y++) {
			for (int x = fromX; x < toX; x++) {
				int color = texels.applyAsInt(x, y);
				int alpha = color >>> 24;
				double weight = blends ? alpha / 255.0 : alpha < HOLE ? 0 : 1;
				red += weight * LIGHT[color & 0xFF];
				green += weight * LIGHT[color >> 8 & 0xFF];
				blue += weight * LIGHT[color >> 16 & 0xFF];
				sum += weight;
			}
		}
		if (sum == 0) {
			return new TextureMean(0, 0, 0, 0);
		}
		return new TextureMean((float) (red / sum), (float) (green / sum), (float) (blue / sum),
				(float) (sum / ((toX - fromX) * (toY - fromY))));
	}
}
