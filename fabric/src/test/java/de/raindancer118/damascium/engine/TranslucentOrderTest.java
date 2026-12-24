package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TranslucentOrderTest {
	/** One horizontal quad per height, the height also tells them apart later. */
	private static int[] stack(float... heights) {
		int[] quads = new int[heights.length * Quads.INTS];
		for (int i = 0; i < heights.length; i++) {
			for (int c = 0; c < 4; c++) {
				Quads.corner(quads, i * Quads.INTS + c * Quads.CORNER_INTS, c >> 1, heights[i], (c + 1 >> 1) % 2, -1, 0, 0, 0);
			}
		}
		return quads;
	}

	@Test
	void aSingleSurfaceNeedsNoOrder() {
		assertFalse(TranslucentOrder.dependsOnCamera(stack(3, 3, 3), 3));
		assertTrue(TranslucentOrder.dependsOnCamera(stack(3, 3, 4), 3));
	}

	@Test
	void sortsFarToNear() {
		int[] from = stack(5, 1, 9, 3);
		int[] to = new int[from.length];
		TranslucentOrder.sort(from, to, 4, 0.5f, 10, 0.5f);
		for (int i = 0; i < 4; i++) {
			assertEquals(new float[] {1, 3, 5, 9}[i], Quads.position(Quads.y(to, i * Quads.INTS)));
		}
		TranslucentOrder.sort(from, to, 4, 0.5f, 4.5f, 0.5f);
		assertEquals(9, Quads.position(Quads.y(to, 0)));
		assertEquals(5, Quads.position(Quads.y(to, 3 * Quads.INTS)));
	}

	/**
	 * The surface of a lake as Minecraft builds it: each block once from above and once from below.
	 * @param up what each quad faces, its number is its light
	 */
	private static int[] lake(float height, boolean... up) {
		int[] quads = new int[up.length * Quads.INTS];
		for (int i = 0; i < up.length; i++) {
			for (int c = 0; c < 4; c++) {
				int turned = up[i] ? c : 3 - c;
				Quads.corner(quads, i * Quads.INTS + c * Quads.CORNER_INTS, turned >> 1, height, (turned + 1 >> 1) % 2, -1, 0, 0, i);
			}
			assertEquals(up[i] ? Quads.UP : Quads.DOWN, Quads.side(quads, i * Quads.INTS));
		}
		return quads;
	}

	private static int number(int[] quads, int quad) {
		return quads[quad * Quads.INTS + 1] >>> 16;
	}

	@Test
	void aLakeKeepsItsOrderOnEitherSide() {
		int[] quads = lake(3, true, false, true, false, false, true);
		int[] marks = {10, 11, 12, 13, 14, 15};
		assertEquals(3, TranslucentOrder.upFirst(quads, marks, 6));
		int[] order = {0, 2, 5, 1, 3, 4};
		for (int i = 0; i < 6; i++) {
			assertEquals(order[i], number(quads, i));
			assertEquals(10 + order[i], marks[i]);
			assertEquals(i < 3 ? Quads.UP : Quads.DOWN, Quads.side(quads, i * Quads.INTS));
		}
	}

	@Test
	void aSurfaceWithoutBacksIsLeftAlone() {
		int[] quads = lake(3, true, true);
		assertEquals(2, TranslucentOrder.upFirst(quads, new int[2], 2));
		assertEquals(1, number(quads, 1));
		assertEquals(0, TranslucentOrder.upFirst(lake(3, false, false), new int[2], 2));
	}

	/** What is on two levels covers each other, and what stands upright can be seen from everywhere. */
	@Test
	void onlyASingleLevelMayBeSplit() {
		int[] quads = lake(3, false, true, true);
		System.arraycopy(lake(4, true), 0, quads, 2 * Quads.INTS, Quads.INTS);
		int[] before = quads.clone();
		assertEquals(-1, TranslucentOrder.upFirst(quads, new int[3], 3));
		assertArrayEquals(before, quads);
		int[] wall = lake(3, true, false);
		for (int c = 0; c < 4; c++) {
			Quads.corner(wall, Quads.INTS + c * Quads.CORNER_INTS, 2, c >> 1, (c + 1 >> 1) % 2, -1, 0, 0, 1);
		}
		assertEquals(-1, TranslucentOrder.upFirst(wall, new int[2], 2));
	}
}
