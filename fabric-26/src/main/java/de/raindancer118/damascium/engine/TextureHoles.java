package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.NativeImage;

/** An animated texture that knows whether something can be seen through it in any of its pictures. */
public interface TextureHoles {
	/** Blocks with holes leave out what is below half of 255. A texture that never gets there cannot open or close one. */
	int HOLE = 128;

	void damascium$setHoles(boolean holes);

	static boolean areIn(NativeImage image) {
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				if (image.getPixel(x, y) >>> 24 < HOLE) {
					return true;
				}
			}
		}
		return false;
	}
}
