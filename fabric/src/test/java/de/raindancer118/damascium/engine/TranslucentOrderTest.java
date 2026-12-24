package de.raindancer118.damascium.engine;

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
}
