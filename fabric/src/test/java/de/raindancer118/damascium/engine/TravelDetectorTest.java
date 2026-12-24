package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class TravelDetectorTest {
	/** Far from zero, like the clock of a real computer, and close to where it starts anew. */
	private static final long[] STARTS = {0, 123_456_789_012_345L, Long.MAX_VALUE - 5_000_000_000L, Long.MIN_VALUE};

	/** @return the part of twenty seconds that counts as travelling at so many blocks per second */
	private static double travelling(long start, double speed) {
		var pace = new TravelDetector(start);
		long chunk = 0;
		int yes = 0;
		for (int frame = 0; frame < 2000; frame++) {
			long now = start + frame * 10_000_000L;
			long here = (long) Math.floor((7 + speed * frame / 100) / 16);
			if (here != chunk || frame == 0) {
				chunk = here;
				pace.crossed(now);
			}
			yes += pace.isTravelling(now) ? 1 : 0;
		}
		return yes / 2000.0;
	}

	@Test
	void fliesButDoesNotWalk() {
		for (long start : STARTS) {
			assertEquals(0, travelling(start, 0));
			// Coming into the world counts as the first chunk
			assertEquals(0, travelling(start, 4.3), 0.06);
			assertEquals(1, travelling(start, 11), 0.06);
			assertEquals(1, travelling(start, 33), 0.06);
		}
	}

	@Test
	void aJumpSomewhereElseIsNotAJourney() {
		var pace = new TravelDetector(0);
		pace.crossed(1);
		assertFalse(pace.isTravelling(2));
		pace.crossed(10_000_000_000L);
		assertFalse(pace.isTravelling(10_000_000_001L));
	}
}
