package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** That the pairs show what the two quads showed is up to MesherTest, which takes them apart again. */
class QuadPairsTest {
	private static final int LIGHT = 0xF00070;
	private static final int GREEN = 0x55AA33;

	private static int[] quads(int kind, int color) {
		int[] quads = new int[2 * Quads.INTS];
		float[][] places = kind == QuadPairs.FLOWER
				? new float[][] {{0.95F, 1, 0.95F}, {0.95F, 0, 0.95F}, {0.05F, 0, 0.05F}, {0.05F, 1, 0.05F}}
				: new float[][] {{0, 0.875F, 0}, {0, 0.875F, 1}, {1, 0.875F, 1}, {1, 0.875F, 0}};
		for (int i = 0; i < 4; i++) {
			int back = QuadPairs.back(kind, i);
			int look = kind == QuadPairs.FLOWER ? i : back;
			Quads.corner(quads, i * Quads.CORNER_INTS, places[i][0], places[i][1], places[i][2], color, i / 8F, i / 16F, LIGHT + i);
			Quads.corner(quads, Quads.INTS + i * Quads.CORNER_INTS, places[back][0], places[back][1], places[back][2], color, look / 8F,
					look / 16F, LIGHT + look);
		}
		return quads;
	}

	@Test
	void whatIsLeftKeepsColourAndBrightness() {
		for (int kind : new int[] {QuadPairs.FLOWER, QuadPairs.WATER}) {
			for (int brightness : new int[] {1, 127, 128, 255}) {
				int[] quads = quads(kind, GREEN | brightness << 24);
				int[] before = quads.clone();
				assertFalse(QuadPairs.isPair(quads, 0));
				assertTrue(QuadPairs.join(quads, Quads.INTS, kind));
				assertTrue(QuadPairs.isPair(quads, 0));
				assertEquals(GREEN, quads[2]);
				assertEquals(brightness, quads[6]);
				for (int i = 0; i < Quads.INTS; i++) {
					if (i % Quads.CORNER_INTS != 2) {
						assertEquals(before[i], quads[i]);
					}
				}
			}
		}
	}

	@Test
	void everyDifferenceKeepsBoth() {
		for (int kind : new int[] {QuadPairs.FLOWER, QuadPairs.WATER}) {
			for (int i = 0; i < 2 * Quads.INTS; i++) {
				for (int bit : new int[] {3, 12, 19, 27}) {
					int[] quads = quads(kind, GREEN | 200 << 24);
					quads[i] ^= 1 << bit;
					int[] before = quads.clone();
					assertFalse(QuadPairs.join(quads, Quads.INTS, kind), "number " + i);
					assertArrayEquals(before, quads);
				}
			}
		}
	}

	@Test
	void theOtherKindOfBackIsNone() {
		assertFalse(QuadPairs.join(quads(QuadPairs.FLOWER, GREEN | 200 << 24), Quads.INTS, QuadPairs.WATER));
		assertFalse(QuadPairs.join(quads(QuadPairs.WATER, GREEN | 200 << 24), Quads.INTS, QuadPairs.FLOWER));
	}

	/** A black quad could look like one, so it loses the colour nobody sees. */
	@Test
	void darknessIsNoPair() {
		int[] quads = quads(QuadPairs.FLOWER, GREEN);
		assertFalse(QuadPairs.join(quads, Quads.INTS, QuadPairs.FLOWER));
		assertTrue(QuadPairs.isPair(quads, 0));
		QuadPairs.disguise(quads, 0);
		assertFalse(QuadPairs.isPair(quads, 0));
		for (int i = 2; i < Quads.INTS; i += Quads.CORNER_INTS) {
			assertEquals(0, quads[i] >>> 24);
		}
		int[] lit = quads(QuadPairs.FLOWER, GREEN | 1 << 24);
		int[] before = lit.clone();
		QuadPairs.disguise(lit, 0);
		assertArrayEquals(before, lit);
	}
}
