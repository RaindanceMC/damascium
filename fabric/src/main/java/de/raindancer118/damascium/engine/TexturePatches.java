package de.raindancer118.damascium.engine;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

/** Rectangles of pixels on their way into a texture, cut into the tiles that one group of moving.csh writes. */
final class TexturePatches {
	private static final int TILE = 8;

	private int[] tiles = new int[4 * 512];
	private int count;
	private long pixels = MemoryUtil.nmemAllocChecked(4L << 15);
	private int room = 1 << 15;
	private int used;
	private final LongOpenHashSet places = new LongOpenHashSet();

	static int tiles(int width, int height) {
		return (width + TILE - 1) / TILE * ((height + TILE - 1) / TILE);
	}

	private static long place(int level, int x, int y) {
		return (long) level << 32 | y << 16 | x;
	}

	boolean isFree(int level, int x, int y) {
		return !places.contains(place(level, x, y));
	}

	/** @return where the pixels have to go right away, row by row without gaps */
	long add(int level, int x, int y, int width, int height) {
		places.add(place(level, x, y));
		int needed = 4 * (count + tiles(width, height));
		if (needed > tiles.length) {
			tiles = Arrays.copyOf(tiles, Math.max(needed, 2 * tiles.length));
		}
		for (int row = 0; row < height; row += TILE) {
			for (int column = 0; column < width; column += TILE) {
				int at = 4 * count++;
				tiles[at] = y + row << 16 | x + column;
				tiles[at + 1] = Math.min(TILE, height - row) << 12 | Math.min(TILE, width - column) << 8 | level;
				tiles[at + 2] = used + row * width + column;
				tiles[at + 3] = width;
			}
		}
		int first = used;
		used += width * height;
		if (used > room) {
			room = Math.max(used, 2 * room);
			pixels = MemoryUtil.nmemReallocChecked(pixels, 4L * room);
		}
		return pixels + 4L * first;
	}

	void clear() {
		count = 0;
		used = 0;
		places.clear();
	}

	/** Of each tile: place, size and level, its first pixel, and how many pixels further the next row begins. */
	int[] tiles() {
		return tiles;
	}

	int count() {
		return count;
	}

	long pixels() {
		return pixels;
	}

	/** In pixels. */
	int used() {
		return used;
	}

	void free() {
		MemoryUtil.nmemFree(pixels);
	}
}
