package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WakesTest {
	@Test
	void aWakeComesAndFadesWithoutAJump() {
		assertEquals(0, Wakes.left(0));
		assertEquals(0, Wakes.left(50), 1e-6);
		for (float ticks = 0; ticks < 60; ticks += 0.05F) {
			assertTrue(Math.abs(Wakes.left(ticks + 0.05F) - Wakes.left(ticks)) < 0.03F, "" + ticks);
		}
	}
}
