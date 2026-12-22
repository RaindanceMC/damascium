package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class QuadsTest {
	static int[] quad(float... xyz) {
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
	void boxesEncloseTheQuad() {
		int[] quad = quad(0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0);
		assertEquals(256 | 288 << 10 | 256 << 20, Quads.low(quad, 0));
		assertEquals(288 | 288 << 10 | 288 << 20, Quads.high(quad, 0));
		int[] uneven = quad(0.01f, 0, 0, 0.99f, 0, 0, 0.99f, 1, 0, 0.01f, 1, 0);
		assertEquals(256, Quads.low(uneven, 0) & 1023);
		assertEquals(288, Quads.high(uneven, 0) & 1023);
	}
}
