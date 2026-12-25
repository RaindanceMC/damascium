package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HeartRimTest {
	@Test
	void itBeginsBelowSixHeartsAndGrows() {
		assertEquals(0, HeartRim.danger(20, 20));
		assertEquals(0, HeartRim.danger(12, 20));
		double last = 0;
		for (int health = 11; health >= 0; health--) {
			double now = HeartRim.danger(health, 20);
			assertTrue(now > last, health + " half hearts");
			last = now;
		}
		assertEquals(1, last);
	}

	/** With three hearts at most it would never end otherwise. */
	@Test
	void whoHasFewHeartsHasNoneWhenHealthy() {
		assertEquals(0, HeartRim.danger(6, 6));
		assertTrue(HeartRim.danger(3, 6) > 0);
		assertEquals(0, HeartRim.danger(14, 40));
	}

	/** It would stay in all that follows from it. */
	@Test
	void nonsenseIsNoDanger() {
		assertEquals(0, HeartRim.danger(Float.NaN, 20));
		assertEquals(0, HeartRim.danger(0, 0));
	}

	@Test
	void theMiddleOfThePictureStaysClear() {
		for (double angle = 0; angle < 7; angle += 0.1) {
			for (double far = 0; far <= HeartRim.CLEAR; far += 0.05) {
				double x = Math.cos(angle) * far;
				double y = Math.sin(angle) * far;
				assertEquals(0, HeartRim.opacity(HeartRim.distance(x, y)), 1e-9);
			}
		}
		assertEquals(1, HeartRim.opacity(HeartRim.distance(1, 1)));
		assertTrue(HeartRim.opacity(HeartRim.distance(1, 0)) > 0.3);
	}

	/** Two bumps, and no jump where it begins again. */
	@Test
	void itBeatsLikeAHeart() {
		int tops = 0;
		for (int i = 1; i < 1000; i++) {
			double before = HeartRim.beat((i - 1) / 1000.0);
			double now = HeartRim.beat(i / 1000.0);
			double after = HeartRim.beat((i + 1) / 1000.0);
			assertTrue(Math.abs(now - before) < 0.02);
			tops += now > before && now >= after ? 1 : 0;
		}
		assertEquals(2, tops);
		assertEquals(HeartRim.beat(0), HeartRim.beat(1), 0.01);
	}
}
