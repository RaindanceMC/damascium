package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import java.util.HashMap;
import java.util.Map;

/** How large the textures of the game are */
public final class AtlasSizes {
	private static final Map<Integer, int[]> SIZES = new HashMap<>();

	private AtlasSizes() {
	}

	/** Called whenever an atlas was put together. */
	public static void stitched(int texture, int width, int height) {
		SIZES.put(texture, new int[] {width, height});
	}

	/** 0 for everything that is no atlas */
	static void size(int texture, int[] to) {
		var size = SIZES.get(texture);
		to[0] = size == null ? 0 : size[0];
		to[1] = size == null ? 0 : size[1];
	}

	static void anySize(int texture, int[] to) {
		size(texture, to);
		if (to[0] == 0 && texture > 0) {
			to[0] = glGetTextureLevelParameteri(texture, 0, GL_TEXTURE_WIDTH);
			to[1] = glGetTextureLevelParameteri(texture, 0, GL_TEXTURE_HEIGHT);
		}
	}
}
