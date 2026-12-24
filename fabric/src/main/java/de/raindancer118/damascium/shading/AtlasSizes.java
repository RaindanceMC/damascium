package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import java.util.HashMap;
import java.util.Map;

/** How large the textures of the game are. The driver knows as well, but asking it takes long. */
public final class AtlasSizes {
	/** By the number of the texture, width and height. */
	private static final Map<Integer, int[]> SIZES = new HashMap<>();

	private AtlasSizes() {}

	/** Called whenever an atlas was put together. */
	public static void stitched(int texture, int width, int height) {
		SIZES.put(texture, new int[] {width, height});
	}

	/** @param to gets the width and the height, 0 for everything that is no atlas */
	static void size(int texture, int[] to) {
		var size = SIZES.get(texture);
		to[0] = size == null ? 0 : size[0];
		to[1] = size == null ? 0 : size[1];
	}

	/** @param to gets the width and the height, 0 without a texture */
	static void anySize(int texture, int[] to) {
		size(texture, to);
		if (to[0] == 0 && texture > 0) {
			to[0] = glGetTextureLevelParameteri(texture, 0, GL_TEXTURE_WIDTH);
			to[1] = glGetTextureLevelParameteri(texture, 0, GL_TEXTURE_HEIGHT);
		}
	}
}
