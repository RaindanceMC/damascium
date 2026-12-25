package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RoofsTest {
	private int asked;
	private int roof = 70;

	private final Roofs roofs = new Roofs(new Roofs.Look() {
		@Override
		public int height(int x, int z) {
			asked++;
			return roof + x;
		}

		@Override
		public int light(int x, int height, int z) {
			return 9;
		}

		@Override
		public boolean rains(int x, int height, int z) {
			return x >= 0;
		}
	});

	@Test
	void asksOnceForEachColumn() {
		for (int i = 0; i < 100; i++) {
			assertEquals(75, roofs.height(5, -3));
		}
		assertTrue(roofs.rains(5, -3));
		assertEquals(9 | 15 << 8, roofs.light(5, -3));
		assertEquals(1, asked);
	}

	@Test
	void keepsColumnsApartThatShareAPlace() {
		assertEquals(71, roofs.height(1, 0));
		assertEquals(135, roofs.height(65, 0));
		assertEquals(7, roofs.height(-63, 0));
		assertFalse(roofs.rains(-63, 0));
		assertEquals(71, roofs.height(1, 0));
	}

	@Test
	void seesWhatHasBeenBuilt() {
		roofs.height(0, 0);
		roof = 90;
		for (int i = 0; i < 64; i++) {
			roofs.tick();
		}
		assertEquals(90, roofs.height(0, 0));
	}
}
