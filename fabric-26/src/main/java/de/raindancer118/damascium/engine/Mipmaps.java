package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;

/** Smaller versions of a picture, for textures that Minecraft does not make any for. */
final class Mipmaps {
	private static final int CHANNELS = 4;

	private Mipmaps() {}

	/**
	 * Replaces a picture by one of half the size, each pixel the mean of four.
	 *
	 * @param texels four bytes each. Behind the smaller picture there is something left of the larger one
	 * @param width even, like the height
	 */
	static void halve(ByteBuffer texels, int width, int height) {
		for (int y = 0; y < height / 2; y++) {
			for (int x = 0; x < width / 2; x++) {
				int from = CHANNELS * (2 * y * width + 2 * x);
				int to = CHANNELS * (y * (width / 2) + x);
				for (int i = 0; i < CHANNELS; i++) {
					int sum = at(texels, from + i) + at(texels, from + CHANNELS + i) + at(texels, from + CHANNELS * width + i)
							+ at(texels, from + CHANNELS * (width + 1) + i);
					texels.put(to + i, (byte) (sum + 2 >> 2));
				}
			}
		}
	}

	private static int at(ByteBuffer texels, int index) {
		return texels.get(index) & 0xFF;
	}
}
