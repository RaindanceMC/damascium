package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

class AnimatedTexturesTest {
	private static final int SIZE = 256;

	private final Random random = new Random(18);
	private final TexturePatches patches = new TexturePatches();

	@AfterEach
	void free() {
		patches.free();
	}

	/** Copies the rectangle like glTexSubImage2D does, and hands it to the patches. */
	private void upload(int[][] atlas, int level, int x, int y, int width, int height) {
		long to = patches.add(level, x, y, width, height);
		for (int i = 0; i < width * height; i++) {
			int pixel = random.nextInt();
			atlas[level][(y + i / width) * SIZE + x + i % width] = pixel;
			MemoryUtil.memPutInt(to + 4L * i, pixel);
		}
	}

	/** What moving.csh does. */
	private void shader(int[][] atlas) {
		int[] tiles = patches.tiles();
		for (int group = 0; group < patches.count(); group++) {
			int at = 4 * group;
			for (int y = 0; y < 8; y++) {
				for (int x = 0; x < 8; x++) {
					if (x < (tiles[at + 1] >> 8 & 15) && y < (tiles[at + 1] >> 12 & 15)) {
						int texel = ((tiles[at] >>> 16) + y) * SIZE + (tiles[at] & 0xFFFF) + x;
						atlas[tiles[at + 1] & 7][texel] = MemoryUtil
								.memGetInt(patches.pixels() + 4L * (tiles[at + 2] + y * tiles[at + 3] + x));
					}
				}
			}
		}
	}

	@Test
	void tilesWriteWhatSingleUploadsWould() {
		for (int round = 0; round < 50; round++) {
			var expected = new int[AnimatedTextures.LEVELS][SIZE * SIZE];
			var made = new int[AnimatedTextures.LEVELS][SIZE * SIZE];
			patches.clear();
			for (int row = 0; row < 4; row++) {
				for (int column = 0; column < 4; column++) {
					int width = 1 + random.nextInt(64);
					int height = 1 + random.nextInt(64);
					for (int level = 0; level < AnimatedTextures.LEVELS && width >> level > 0 && height >> level > 0; level++) {
						upload(expected, level, 64 * column >> level, 64 * row >> level, width >> level, height >> level);
					}
				}
			}
			shader(made);
			for (int level = 0; level < AnimatedTextures.LEVELS; level++) {
				assertArrayEquals(expected[level], made[level]);
			}
		}
	}

	@Test
	void aSpriteOfMinecraftNeedsEightTiles() {
		for (int level = 0; level < 5; level++) {
			patches.add(level, 0, 0, 16 >> level, 16 >> level);
		}
		assertEquals(8, patches.count());
		assertEquals(256 + 64 + 16 + 4 + 1, patches.used());
	}

	@Test
	void theSamePlaceIsNotTakenTwice() {
		assertTrue(patches.isFree(1, 8, 8));
		patches.add(1, 8, 8, 8, 8);
		assertFalse(patches.isFree(1, 8, 8));
		assertTrue(patches.isFree(0, 8, 8));
		assertTrue(patches.isFree(1, 16, 8));
		patches.clear();
		assertTrue(patches.isFree(1, 8, 8));
	}

	/** SpriteContents.InterpolationData.mix. */
	private static int mix(double share, int now, int next) {
		return (int) (share * (double) now + (1.0 - share) * (double) next);
	}

	@Test
	void blendsLikeMinecraft() {
		int count = 256 * 256;
		long now = MemoryUtil.nmemAlloc(4L * count);
		long next = MemoryUtil.nmemAlloc(4L * count);
		long to = MemoryUtil.nmemAlloc(4L * count);
		for (int i = 0; i < count; i++) {
			// Every pair of bytes in the lowest colour, in another order in the other two
			int a = i & 0xFF;
			int b = i >> 8;
			MemoryUtil.memPutInt(now + 4L * i, random.nextInt(256) << 24 | b << 16 | 255 - a << 8 | a);
			MemoryUtil.memPutInt(next + 4L * i, random.nextInt(256) << 24 | a << 16 | 255 - b << 8 | b);
		}
		var blend = new FrameBlend();
		for (int time : new int[] {1, 2, 3, 5, 7, 8, 10, 40, 300}) {
			for (int passed = 0; passed < time; passed += Math.max(1, time / 13)) {
				double share = 1.0 - (double) passed / time;
				blend.share(passed, time);
				blend.row(now, next, to, count);
				for (int i = 0; i < count; i++) {
					int a = MemoryUtil.memGetInt(now + 4L * i);
					int b = MemoryUtil.memGetInt(next + 4L * i);
					int expected = a & 0xFF000000 | mix(share, a >> 16 & 0xFF, b >> 16 & 0xFF) << 16
							| mix(share, a >> 8 & 0xFF, b >> 8 & 0xFF) << 8 | mix(share, a & 0xFF, b & 0xFF);
					assertEquals(expected, MemoryUtil.memGetInt(to + 4L * i));
				}
			}
		}
		MemoryUtil.nmemFree(now);
		MemoryUtil.nmemFree(next);
		MemoryUtil.nmemFree(to);
	}
}
