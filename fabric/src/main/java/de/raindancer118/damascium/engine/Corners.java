package de.raindancer118.damascium.engine;

import org.lwjgl.opengl.GL30C;

/**
 * The corners of all quads, as the shaders see them. Some drivers let a shader see only 128 megabytes of a buffer, but much more if
 * the buffer is a texture. That is slower elsewhere, so only those get it.
 */
final class Corners {
	/** What a view distance of 32 chunks may need. */
	private static final long ENOUGH = 1L << 30;
	private static final int TEXEL = 4 * Quads.CORNER_INTS;
	/** The defines for the shaders. */
	static final String[] DEFINES = Abilities.OLD ? new String[]{"OLD", "TEXELS"} : areTexels() ? new String[]{"TEXELS"} : new String[0];

	final Buffer buffer;
	private final Texels texels = DEFINES.length == 0 ? null : new Texels(GL30C.GL_RGBA32UI, 0);

	Corners(long quads, long most) {
		buffer = Buffer.large(quads * Quads.BYTES, most * Quads.BYTES);
	}

	private static boolean areTexels() {
		return Boolean.getBoolean("damascium.texels") || Buffer.limit() < ENOUGH && Texels.most() * TEXEL > Buffer.limit();
	}

	/** How many quads the shaders can reach. */
	static long most() {
		return (DEFINES.length == 0 ? Buffer.limit() : Texels.most() * TEXEL) / Quads.BYTES;
	}

	/** @param binding where the shader has the storage buffer, @param name what it calls the texture */
	void bind(Program program, int binding, String name) {
		if (texels == null) {
			buffer.bindStorage(binding);
		} else {
			texels.bind(program, name, buffer);
		}
	}

	/** Without the buffer. */
	void delete() {
		if (texels != null) {
			texels.delete();
		}
	}
}
