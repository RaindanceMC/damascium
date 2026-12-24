package de.raindancer118.damascium.batch;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import org.lwjgl.system.MemoryUtil;

/**
 * Knows the textures in which every pixel is either opaque or not there at all, as in most player skins. It looks at each image that is
 * uploaded, for {@link CutoutConsumer}. Lemma 6 of docs/PROOF.md.
 */
public final class CutoutTextures {
	/** A texture that changes all the time is not worth looking through again and again. */
	private static final int MAX_UPLOADS = 4;
	private static final int MAX_PIXELS = 512 * 512;
	private static final int SPOILED = -1;
	/** By texture: how many images were uploaded since it got its size, or {@link #SPOILED} if one of them has other pixels. */
	private static final Int2IntOpenHashMap UPLOADS = new Int2IntOpenHashMap();

	static {
		UPLOADS.defaultReturnValue(SPOILED);
	}

	private CutoutTextures() {}

	static boolean isCutout(int texture) {
		return UPLOADS.get(texture) > 0;
	}

	/** Has to be called when a texture gets its size, and loses what was in it. */
	public static void prepared(int texture) {
		UPLOADS.put(texture, 0);
	}

	/** Has to be called when somebody asks for a new texture and gets this one. Its number may have been in use before. */
	public static void created(int texture) {
		UPLOADS.remove(texture);
	}

	/**
	 * Has to be called for each upload.
	 *
	 * @param pixels the address of the first one, four bytes each with alpha last. 0 if they have another format or are no whole picture.
	 */
	public static void uploaded(int texture, long pixels, int width, int height, int rowLength) {
		int before = UPLOADS.get(texture);
		if (before != SPOILED) {
			boolean isStillCutout = pixels != 0 && before < MAX_UPLOADS && width * height <= MAX_PIXELS
					&& hasOnlyCutoutPixels(pixels, width, height, rowLength);
			UPLOADS.put(texture, isStillCutout ? before + 1 : SPOILED);
		}
	}

	private static boolean hasOnlyCutoutPixels(long pixels, int width, int height, int rowLength) {
		for (int y = 0; y < height; y++) {
			long row = pixels + 4L * y * rowLength;
			for (int x = 0; x < width; x++) {
				// 0 and 255 are the only bytes that turn into 0 or 1 this way
				if ((MemoryUtil.memGetByte(row + 4L * x + 3) + 1 & 0xFF) > 1) {
					return false;
				}
			}
		}
		return true;
	}
}
