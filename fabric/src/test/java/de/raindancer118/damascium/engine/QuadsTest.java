package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class QuadsTest {
	private static int[] quad(float... xyz) {
		int[] quad = new int[Quads.INTS];
		for (int i = 0; i < 4; i++) {
			Quads.corner(quad, i * Quads.CORNER_INTS, xyz[3 * i], xyz[3 * i + 1], xyz[3 * i + 2], -1, 0, 0, 0);
		}
		return quad;
	}

	@Test
	void texelsOfABlockAreStoredExactly() {
		for (int i = -16; i <= 32 * 16 - 8 * 16 - 1; i++) {
			float value = i / 16f;
			assertEquals(value, Quads.position(Quads.position(value)));
		}
	}

	@Test
	void lightKeepsBothHalves() {
		int[] quad = new int[Quads.INTS];
		Quads.corner(quad, 0, 0, 0, 0, 0x11223344, 0.5f, 0.25f, 240 << 16 | 176);
		assertEquals(176, quad[1] >> 16 & 0xFF);
		assertEquals(240, quad[1] >>> 24);
		assertEquals(0x11223344, quad[2]);
		assertEquals(0x4000_8000, quad[3]);
	}

	@Test
	void knowsTheSideOfFlatQuads() {
		// Counter-clockwise seen from the outside, like Minecraft's models
		assertEquals(Quads.UP, Quads.side(quad(0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0), 0));
		assertEquals(Quads.DOWN, Quads.side(quad(0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1), 0));
		assertEquals(Quads.NORTH, Quads.side(quad(1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 0), 0));
		assertEquals(Quads.SOUTH, Quads.side(quad(0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1), 0));
		assertEquals(Quads.WEST, Quads.side(quad(0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1), 0));
		assertEquals(Quads.EAST, Quads.side(quad(1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0), 0));
	}

	@Test
	void slopedAndCollapsedQuadsAreAlwaysDrawn() {
		assertEquals(Quads.ANY, Quads.side(quad(0, 1, 0, 0, 0, 0, 1, 0, 1, 1, 1, 1), 0));
		assertEquals(Quads.ANY, Quads.side(quad(0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1, 0), 0));
	}

	@Test
	void aTriangleStillHasASide() {
		assertEquals(Quads.UP, Quads.side(quad(0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1), 0));
	}

	@Test
	void outerPlanesComeFirstAndKeepTheirOrder() {
		int[] quads = new int[4 * Quads.INTS];
		float[] heights = {3, 7, 3, 5};
		for (int i = 0; i < heights.length; i++) {
			System.arraycopy(quad(i, heights[i], 0, i, heights[i], 1, i + 1, heights[i], 1, i + 1, heights[i], 0), 0, quads, i * Quads.INTS, Quads.INTS);
		}
		assertArrayEquals(new int[]{1, 3, 0, 2}, Quads.outerFirst(quads, 4, Quads.UP));
		assertArrayEquals(new int[]{0, 2, 3, 1}, Quads.outerFirst(quads, 4, Quads.DOWN));
		assertNull(Quads.outerFirst(quads, 4, Quads.ANY));
		assertNull(Quads.outerFirst(quads, 2, Quads.DOWN), "already in order");
	}

	@Test
	void boxesEncloseTheQuad() {
		int[] quad = quad(0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0);
		assertEquals(256 | 288 << 10 | 256 << 20, Quads.low(quad, 0));
		assertEquals(288 | 288 << 10 | 288 << 20, Quads.high(quad, 0));
		int[] uneven = quad(0.01f, 0, 0, 0.99f, 0, 0, 0.99f, 1, 0, 0.01f, 1, 0);
		assertEquals(256, Quads.low(uneven, 0) & 1023);
		assertEquals(288, Quads.high(uneven, 0) & 1023);
	}

	@Test
	void overlaysOfOneBlockStayTogether() {
		// 31 single quads, then two on the same side of the same block. Those must not end up in different blocks of 32.
		int[] quads = new int[33 * Quads.INTS];
		for (int i = 0; i < 33; i++) {
			int at = Math.min(i, 31);
			System.arraycopy(quad(at % 16, 1, at / 16, at % 16, 1, at / 16 + 1, at % 16 + 1, 1, at / 16 + 1, at % 16 + 1, 1, at / 16), 0, quads, i * Quads.INTS, Quads.INTS);
		}
		assertEquals(2, Quads.together(quads, 33, null, 31, Quads.UP));
		assertEquals(1, Quads.together(quads, 33, null, 30, Quads.UP));
		assertEquals(1, Quads.gap(31, 2));
		assertEquals(0, Quads.gap(30, 2));
		assertEquals(0, Quads.gap(32, 32));
		assertEquals(0, Quads.gap(5, 40), "too many to keep together anyway");
	}
}
