package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class CloudCellsTest {
	private static final int WHITE = -1;

	private static int[] sky(int... xz) {
		int[] pixels = new int[CloudCells.SIZE * CloudCells.SIZE];
		for (int i = 0; i < xz.length; i += 2) {
			pixels[CloudCells.wrap(xz[i]) + CloudCells.wrap(xz[i + 1]) * CloudCells.SIZE] = WHITE;
		}
		return pixels;
	}

	private static int face(int x, int z, int side) {
		return x + 64 | z + 64 << 8 | side << 16;
	}

	private static int[] faces(int[] built) {
		int[] faces = new int[built.length / 2];
		for (int i = 0; i < faces.length; i++) {
			faces[i] = built[2 * i];
		}
		return faces;
	}

	@Test
	void onlySidesTowardsTheCameraExist() {
		assertArrayEquals(new int[] {face(5, -3, CloudCells.BOTTOM), face(5, -3, CloudCells.WEST), face(5, -3, CloudCells.SOUTH)},
				faces(new CloudCells(sky(5, -3)).build(0, 0, true, true)));
		assertArrayEquals(new int[] {face(0, 2, CloudCells.TOP), face(0, 2, CloudCells.NORTH)},
				faces(new CloudCells(sky(0, 2)).build(0, 0, false, true)));
	}

	@Test
	void nothingBetweenTwoCloudsThatTouch() {
		assertArrayEquals(new int[] {face(1, 0, CloudCells.BOTTOM), face(2, 0, CloudCells.BOTTOM), face(1, 0, CloudCells.WEST)},
				faces(new CloudCells(sky(1, 0, 2, 0)).build(0, 0, true, true)));
	}

	@Test
	void flatCloudsHaveNoSides() {
		assertArrayEquals(new int[] {face(5, -3, CloudCells.BOTTOM)}, faces(new CloudCells(sky(5, -3)).build(0, 0, true, false)));
	}

	@Test
	void theTextureRepeats() {
		assertArrayEquals(new int[] {face(3, 0, CloudCells.BOTTOM), face(3, 0, CloudCells.WEST)},
				faces(new CloudCells(sky(1, 0)).build(254, 0, true, true)));
	}

	@Test
	void sidesComeNearToFar() {
		int[] pixels = new int[CloudCells.SIZE * CloudCells.SIZE];
		var random = new Random(1);
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = random.nextBoolean() ? WHITE : 0;
		}
		int last = 0;
		int sides = 0;
		for (int face : faces(new CloudCells(pixels).build(17, 200, true, true))) {
			if (face >> 16 >= CloudCells.WEST) {
				int distance = Math.abs((face & 255) - 64) + Math.abs((face >> 8 & 255) - 64);
				assertTrue(distance >= last);
				last = distance;
				sides++;
			}
		}
		assertTrue(sides > 1000);
	}

	@Test
	void nearlyInvisiblePixelsAreNoCloud() {
		int[] pixels = sky();
		pixels[5] = 31 << 24 | 0xFFFFFF;
		assertEquals(0, new CloudCells(pixels).build(0, 0, true, true).length);
	}
}
