package de.raindancer118.damascium.engine;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;

/**
 * The corners of all quads, as the shaders see them. Some drivers let a shader see only 128 megabytes of a buffer, but much more if the
 * buffer is a texture. That is slower elsewhere, so only those get it. Two gigabytes are the most for the others, so whoever wants to see
 * farther than those reach has the shaders look at several pages of the buffer.
 */
final class CornerViews {
	/** What a view distance of 32 chunks may need. */
	private static final long ENOUGH = 1L << 30;
	private static final int TEXEL = 4 * Quads.CORNER_INTS;
	private static final boolean TEXELS = GpuFeatures.OLD || areTexels();
	/** How many quads the shaders can reach in one page. */
	private static final int PAGE = page();
	private static final int MOST_PAGES = 8;
	private static final int MOST_BLOCKS = TEXELS ? 0
			: Math.min(GL11C.glGetInteger(GL43C.GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS),
					GL11C.glGetInteger(GL43C.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS));
	/** After the bindings of terrain.vsh. */
	private static final int SECOND_PAGE = 4;
	/** In high mountains and deep caves. */
	private static final int QUADS_PER_CHUNK = 4000;

	final Buffer buffer;
	private final int pages;
	private final BufferTexture texels = TEXELS ? new BufferTexture(GL30C.GL_RGBA32UI, 0) : null;

	/** @param pages at most that many are ever needed, see {@link #pages} */
	CornerViews(long quads, long most, int pages) {
		this.pages = pages;
		buffer = Buffer.large(quads * Quads.BYTES, most * Quads.BYTES);
	}

	private static boolean areTexels() {
		return Boolean.getBoolean("damascium.texels") || Buffer.limit() < ENOUGH && BufferTexture.most() * TEXEL > Buffer.limit();
	}

	private static int page() {
		long quads = (TEXELS ? BufferTexture.most() * TEXEL : Buffer.limit()) / Quads.BYTES;
		return (int) Math.min(quads, Integer.getInteger("damascium.pageQuads", 1 << 25)) / Quads.BLOCK * Quads.BLOCK;
	}

	/** @return how many pages the terrain up to this distance may fill: 1, 4 or 8 */
	static int pages(int distance) {
		if (TEXELS) {
			return 1;
		}
		long width = 2L * distance + 1;
		long wanted = width * width * QUADS_PER_CHUNK / PAGE;
		int pages = wanted < 1 ? 1 : wanted < 4 ? 4 : MOST_PAGES;
		while (pages > 1 && SECOND_PAGE + pages - 1 > MOST_BLOCKS) {
			pages = pages == MOST_PAGES ? 4 : 1;
		}
		return pages;
	}

	/** How many quads the shaders can reach. */
	static long most(int pages) {
		return (long) pages * PAGE;
	}

	/** The defines for the shaders. */
	static String[] defines(int pages) {
		return GpuFeatures.OLD ? new String[] {"OLD", "TEXELS"}
				: TEXELS ? new String[] {"TEXELS"} : pages > 1 ? new String[] {"PAGES " + pages, "PAGE " + 4 * PAGE + "u"} : new String[0];
	}

	static boolean isTexture() {
		return TEXELS;
	}

	/**
	 * @param binding where the shader has the storage buffer
	 * @param name what it calls the texture
	 */
	void bind(Program program, int binding, String name) {
		if (texels != null) {
			texels.bind(program, name, buffer);
		} else if (pages == 1) {
			buffer.bindStorage(binding);
		} else {
			long size = (long) PAGE * Quads.BYTES;
			buffer.bindStorage(binding, 0, size);
			for (int page = 1; page < pages; page++) {
				buffer.bindStorage(SECOND_PAGE + page - 1, page * size, size);
			}
		}
	}

	/** Without the buffer. */
	void delete() {
		if (texels != null) {
			texels.delete();
		}
	}
}
