package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL45C.*;

import de.raindancer118.damascium.shaders.TextureFormat;

/** What making a texture has in common, whatever is going to be in it. */
final class GlTextures {
	private GlTextures() {}

	/** @return the format for the driver, which wants to know how many bits a plain "RGBA" has */
	static int sizedFormat(TextureFormat format) {
		return format == TextureFormat.RGBA ? GL_RGBA8 : format.id;
	}

	/** @return how many sizes a texture has if each is half as large as the one before, down to a single pixel */
	static int mipmapLevels(int size) {
		return 32 - Integer.numberOfLeadingZeros(size);
	}

	/** Outside of the texture its border goes on. */
	static void setSampling(int texture, int filter) {
		setSampling(texture, filter, filter);
	}

	/** @param smaller the filter for when the texture is seen smaller than it is */
	static void setSampling(int texture, int smaller, int larger) {
		glTextureParameteri(texture, GL_TEXTURE_MIN_FILTER, smaller);
		glTextureParameteri(texture, GL_TEXTURE_MAG_FILTER, larger);
		glTextureParameteri(texture, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
		glTextureParameteri(texture, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
	}

	/** Copies a whole two-dimensional texture into another one of the same format and size. */
	static void copy(int from, int to, int width, int height) {
		glCopyImageSubData(from, GL_TEXTURE_2D, 0, 0, 0, 0, to, GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
	}

	/**
	 * Gives a color to a single pixel. An upload would read far beyond it if Minecraft has left other steps behind.
	 * @param color red is in the lowest bits
	 */
	static void paint(int texture, int x, int color) {
		glClearTexSubImage(texture, 0, x, 0, 0, 1, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, new int[] {color});
	}
}
