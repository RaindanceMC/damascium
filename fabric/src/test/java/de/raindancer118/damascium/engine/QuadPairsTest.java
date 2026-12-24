package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class QuadPairsTest {
	private static final int LIGHT = 0xF00070;
	private static final int GREEN = 0xFF55AA33;

	private static void corner(int[] to, int quad, int corner, float x, float y, float z, int color, float u, float v) {
		Quads.corner(to, quad * Quads.INTS + corner * Quads.CORNER_INTS, x, y, z, color, u, v, LIGHT);
	}

	/** Both sides of one plane of a flower, the way its model has them. */
	private static int[] flower(float dx, float dz) {
		int[] quads = new int[2 * Quads.INTS];
		float[][] places = {{0.95F + dx, 1, 0.95F + dz}, {0.95F + dx, 0, 0.95F + dz}, {0.05F + dx, 0, 0.05F + dz},
			{0.05F + dx, 1, 0.05F + dz}};
		float[][] uvs = {{0.25F, 0.5F}, {0.25F, 0.75F}, {0.5F, 0.75F}, {0.5F, 0.5F}};
		for (int i = 0; i < 4; i++) {
			corner(quads, 0, i, places[i][0], places[i][1], places[i][2], GREEN, uvs[i][0], uvs[i][1]);
			corner(quads, 1, i, places[3 - i][0], places[3 - i][1], places[3 - i][2], GREEN, uvs[i][0], uvs[i][1]);
		}
		return quads;
	}

	/** Water from above and from below. */
	private static int[] water(float... heights) {
		int[] quads = new int[2 * Quads.INTS];
		for (int quad = 0; quad < 2; quad++) {
			for (int i = 0; i < 4; i++) {
				int j = quad == 0 ? i : 4 - i & 3;
				corner(quads, quad, i, j > 1 ? 1 : 0, heights[j], j == 1 || j == 2 ? 1 : 0, 0xFFE4763F + j, j / 8F, j / 16F);
			}
		}
		return quads;
	}

	/**
	 * The arithmetic of the shader.
	 * @return more than 0 in front of the quad, less behind it
	 */
	private static float side(int[] quads, int at, float x, float y, float z) {
		int b = at + Quads.CORNER_INTS;
		int c = b + Quads.CORNER_INTS;
		int ux = Quads.x(quads, b) - Quads.x(quads, at);
		int uy = Quads.y(quads, b) - Quads.y(quads, at);
		int uz = Quads.z(quads, b) - Quads.z(quads, at);
		int vx = Quads.x(quads, c) - Quads.x(quads, at);
		int vy = Quads.y(quads, c) - Quads.y(quads, at);
		int vz = Quads.z(quads, c) - Quads.z(quads, at);
		return (uy * vz - uz * vy) * ((x + 8) * 2048 - Quads.x(quads, at)) + (uz * vx - ux * vz) * ((y + 8) * 2048 - Quads.y(quads, at))
				+ (ux * vy - uy * vx) * ((z + 8) * 2048 - Quads.z(quads, at));
	}

	/** What facing in terrain.vsh makes of it. */
	private static int[] seen(int[] quads, int kind, float x, float y, float z) {
		int[] quad = Arrays.copyOf(quads, Quads.INTS);
		if (!QuadPairs.isPair(quad, 0)) {
			return quad;
		}
		int[] turned = quad.clone();
		boolean back = side(quad, 0, x, y, z) < 0;
		for (int i = 0; i < 4; i++) {
			int at = i * 4;
			if (back) {
				int other = 4 * (kind == QuadPairs.FLOWER ? 3 - i : 4 - i & 3);
				turned[at] = quad[other];
				turned[at + 1] = kind == QuadPairs.FLOWER ? quad[at + 1] & 0xFFFF0000 | quad[other + 1] & 0xFFFF : quad[other + 1];
				turned[at + 2] = quad[kind == QuadPairs.FLOWER ? at + 2 : other + 2];
				turned[at + 3] = quad[kind == QuadPairs.FLOWER ? at + 3 : other + 3];
			}
			turned[at + 2] |= 0xFF000000;
		}
		return turned;
	}

	private static boolean isFront(int[] quads, int quad, float x, float y, float z) {
		var corners = new Vector3f[3];
		for (int i = 0; i < 3; i++) {
			int at = quad * Quads.INTS + i * 4;
			corners[i] = new Vector3f(Quads.position(Quads.x(quads, at)), Quads.position(Quads.y(quads, at)),
					Quads.position(Quads.z(quads, at)));
		}
		var normal = corners[1].sub(corners[0], new Vector3f()).cross(corners[2].sub(corners[0], new Vector3f()));
		return normal.dot(new Vector3f(x, y, z).sub(corners[0])) > 0;
	}

	private static void showsTheRightOne(int[] quads, int kind) {
		int[] before = quads.clone();
		assertTrue(QuadPairs.join(quads, Quads.INTS, kind));
		var random = new Random(7);
		int fronts = 0;
		for (int i = 0; i < 1000; i++) {
			float x = random.nextFloat(-40, 40);
			float y = random.nextFloat(-40, 40);
			float z = random.nextFloat(-40, 40);
			boolean first = isFront(before, 0, x, y, z);
			assertEquals(first, !isFront(before, 1, x, y, z));
			fronts += first ? 1 : 0;
			int from = first ? 0 : Quads.INTS;
			assertArrayEquals(Arrays.copyOfRange(before, from, from + Quads.INTS), seen(quads, kind, x, y, z));
		}
		assertTrue(fronts > 300 && fronts < 700);
	}

	@Test
	void flowersBecomeOneFace() {
		showsTheRightOne(flower(0, 0), QuadPairs.FLOWER);
		showsTheRightOne(flower(7.13F, 3.77F), QuadPairs.FLOWER);
	}

	@Test
	void waterBecomesOneFace() {
		showsTheRightOne(water(0.875F, 0.875F, 0.875F, 0.875F), QuadPairs.WATER);
		showsTheRightOne(water(0.5F, 0.25F, 0.25F, 0.5F), QuadPairs.WATER);
	}

	@Test
	void bentWaterStaysAsItIs() {
		assertFalse(QuadPairs.join(water(0.5F, 0.25F, 0.5F, 0.5F), Quads.INTS, QuadPairs.WATER));
	}

	@Test
	void everyDifferenceKeepsBoth() {
		for (int kind : new int[] {QuadPairs.FLOWER, QuadPairs.WATER}) {
			for (int i = 0; i < 2 * Quads.INTS; i++) {
				int[] quads = kind == QuadPairs.FLOWER ? flower(0, 0) : water(1, 1, 1, 1);
				quads[i] ^= 1 << (i % 4 == 2 ? 24 : 3);
				int[] before = quads.clone();
				assertFalse(QuadPairs.join(quads, Quads.INTS, kind), "number " + i);
				assertArrayEquals(before, quads);
			}
		}
		assertFalse(QuadPairs.join(flower(0, 0), Quads.INTS, QuadPairs.WATER));
		assertFalse(QuadPairs.join(water(1, 1, 1, 1), Quads.INTS, QuadPairs.FLOWER));
	}

	@Test
	void blackOrTransparentFacesAreNoPair() {
		for (int color : new int[] {0xFF000000, 0x80FFFFFF, 0x00FFFFFF}) {
			int[] quads = flower(0, 0);
			for (int i = 2; i < quads.length; i += 4) {
				quads[i] = color;
			}
			assertFalse(QuadPairs.join(quads, Quads.INTS, QuadPairs.FLOWER));
		}
	}

	@Test
	void invisibleFacesAreNotTakenForPairs() {
		int[] quads = flower(0, 0);
		for (int i = 2; i < quads.length; i += 4) {
			quads[i] = 0x00FFFFFF;
		}
		assertTrue(QuadPairs.isPair(quads, 0));
		QuadPairs.disguise(quads, 0);
		assertFalse(QuadPairs.isPair(quads, 0));
		int[] fading = flower(0, 0);
		fading[2] = 0x00FFFFFF;
		int[] before = fading.clone();
		QuadPairs.disguise(fading, 0);
		assertArrayEquals(before, fading);
		assertFalse(QuadPairs.isPair(fading, 0));
	}

	/** The shader decides for each corner on its own. */
	@Test
	void aSingleColourIsEnoughToBeTakenForAPair() {
		for (int corner = 0; corner < 4; corner++) {
			int[] quads = flower(0, 0);
			for (int i = 0; i < 4; i++) {
				quads[i * Quads.CORNER_INTS + 2] = i == corner ? 0x00FFFFFF : 0;
			}
			QuadPairs.disguise(quads, 0);
			for (int i = 0; i < 4; i++) {
				assertEquals(0, quads[i * Quads.CORNER_INTS + 2]);
			}
		}
	}
}
