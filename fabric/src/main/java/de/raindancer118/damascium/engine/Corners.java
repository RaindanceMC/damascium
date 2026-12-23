package de.raindancer118.damascium.engine;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL45C;

/**
 * The corners of all quads, as the shaders see them. Some drivers let a shader see only 128 megabytes of a buffer, but much more if
 * the buffer is a texture. That is slower elsewhere, so only those get it.
 */
final class Corners {
	/** What a view distance of 32 chunks may need. */
	private static final long ENOUGH = 1L << 30;
	private static final int TEXEL = 4 * Quads.CORNER_INTS;
	/** The define for the shaders, or nothing. */
	static final String[] DEFINES = areTexels() ? new String[]{"TEXELS"} : new String[0];

	final Buffer buffer;
	private final int texture;
	/** The last one, no shader pack uses that many. */
	private final int unit = GL11C.glGetInteger(GL20C.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) - 1;
	private int shown;

	Corners(long quads, long most) {
		buffer = Buffer.large(quads * Quads.BYTES, most * Quads.BYTES);
		texture = DEFINES.length == 0 ? 0 : GL45C.glCreateTextures(GL31C.GL_TEXTURE_BUFFER);
	}

	private static boolean areTexels() {
		return Boolean.getBoolean("damascium.texels") || Buffer.limit() < ENOUGH && texels() * TEXEL > Buffer.limit();
	}

	private static long texels() {
		return GL11C.glGetInteger(GL31C.GL_MAX_TEXTURE_BUFFER_SIZE);
	}

	/** How many quads the shaders can reach. */
	static long most() {
		return (DEFINES.length == 0 ? Buffer.limit() : texels() * TEXEL) / Quads.BYTES;
	}

	/** @param binding where the shader has the storage buffer, @param name what it calls the texture */
	void bind(Program program, int binding, String name) {
		if (texture == 0) {
			buffer.bindStorage(binding);
			return;
		}
		if (shown != buffer.id()) {
			shown = buffer.id();
			GL45C.glTextureBuffer(texture, GL30C.GL_RGBA32UI, shown);
		}
		GL45C.glBindTextureUnit(unit, texture);
		program.set(name, unit);
	}

	/** Without the buffer. */
	void delete() {
		GL11C.glDeleteTextures(texture);
	}
}
