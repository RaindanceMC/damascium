package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CapesTest {
	/** Minecraft's angle is that of the middle, so a bent cape reaches as far from the back as a straight one. */
	@Test
	void theMiddleHangsAsInMinecraft() {
		for (float lifted : new float[] {6, 40, 100}) {
			double sum = 0;
			double angle = 0;
			for (int row = 0; row < 16; row++) {
				for (int step = 0; step < 32; step++) {
					angle += Capes.turn(row, lifted, step) / 32;
				}
				sum += angle;
			}
			assertEquals(0, sum / 16, 0.01);
		}
	}

	@Test
	void theTopStaysAtTheShoulders() {
		assertEquals(Capes.turn(0, 30, 0), Capes.turn(0, 30, 8));
	}
}
