package de.raindancer118.damascium.batch;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import org.lwjgl.system.MemoryUtil;

/** Knows the textures in which every pixel is either opaque or not there at all. Player skins mostly are like that. */
public final class CutoutTextures {
	/** A texture that changes all the time is not worth looking through again and again. */
	private static final int MOST_UPLOADS = 4;
	private static final int LARGEST = 512 * 512;
	private static final int SPOILED = -1;
	/** By texture: how many images were uploaded since it got its size. All of them were sharp, or it is spoiled. */
	private static final Int2IntOpenHashMap UPLOADS = new Int2IntOpenHashMap();

	static {
		UPLOADS.defaultReturnValue(SPOILED);
	}

	private CutoutTextures() {
	}

	static boolean is(int texture) {
		return UPLOADS.get(texture) > 0;
	}

	/** The texture got a size, and lost what was in it. */
	public static void prepared(int texture) {
		UPLOADS.put(texture, 0);
	}

	/** Somebody asked for a texture and got this one. It may have been in use before. */
	public static void created(int texture) {
		UPLOADS.remove(texture);
	}

	/** @param pixels the first one to upload, four bytes each with alpha last, or 0 if it has another format or is no whole picture */
	public static void uploaded(int texture, long pixels, int width, int height, int rowLength) {
		int before = UPLOADS.get(texture);
		if (before != SPOILED) {
			boolean sharp = pixels != 0 && before < MOST_UPLOADS && width * height <= LARGEST && isSharp(pixels, width, height, rowLength);
			UPLOADS.put(texture, sharp ? before + 1 : SPOILED);
		}
	}

	private static boolean isSharp(long pixels, int width, int height, int rowLength) {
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
