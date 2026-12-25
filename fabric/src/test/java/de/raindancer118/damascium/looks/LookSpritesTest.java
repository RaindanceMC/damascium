package de.raindancer118.damascium.looks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LookSpritesTest {
	private static NativeImage texture(int size) {
		var image = new NativeImage(size, size, false);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				image.setPixelRGBA(x, y, 0xFF000000 | x << 8 | y);
			}
		}
		return image;
	}

	@ParameterizedTest
	@ValueSource(ints = {16, 32, 64, 128, 512})
	void leavesAreCutToABush(int size) {
		int side = 2 * Math.min(size, 64);
		try (var leaves = texture(size); var ragged = LookSprites.ragged(leaves, size)) {
			assertEquals(side, ragged.getWidth());
			int filled = 0;
			for (int y = 0; y < side; y++) {
				for (int x = 0; x < side; x++) {
					boolean isLeaf = ragged.getPixelRGBA(x, y) >>> 24 != 0;
					filled += isLeaf ? 1 : 0;
					// Nothing is cut off at the edge
					assertTrue(!isLeaf || Math.abs(x + 0.5 - side / 2.0) <= side / 2.0 - side / 64.0);
				}
			}
			double share = filled / (double) (side * side);
			assertTrue(share > 0.35 && share < 0.65, share + " of it are leaves");
			// Where the block ends, the texture goes on like on the sides
			assertEquals(leaves.getPixelRGBA(0, 0), ragged.getPixelRGBA(side / 4, side / 4) | 0xFF000000);
		}
	}

	@Test
	void hairLeavesGapsWithoutLosingTheColor() {
		try (var wool = texture(16); var hair = LookSprites.hair(wool, 16)) {
			assertEquals(32, hair.getWidth());
			int[] hairs = new int[2];
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 32; x++) {
					int color = hair.getPixelRGBA(x, y);
					hairs[x / 16] += color >>> 24 != 0 ? 1 : 0;
					assertEquals(wool.getPixelRGBA(x % 16, y) >> 8 & 255, color >> 8 & 255, 2);
				}
			}
			assertTrue(hairs[0] > 130 && hairs[0] < 190, hairs[0] + " in the dense layer");
			assertTrue(hairs[1] > 50 && hairs[1] < 100, hairs[1] + " in the other");
		}
	}
}
