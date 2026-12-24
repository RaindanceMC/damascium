package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BackoffTest {
	/** @return in how many of 900 frames it ran, if each time takes this long */
	private static int runs(long nanos) {
		var pause = new Backoff(1000);
		int runs = 0;
		for (int frame = 0; frame < 900; frame++) {
			if (pause.isOver()) {
				pause.took(nanos);
				runs++;
			}
		}
		return runs;
	}

	@Test
	void whatIsFastRunsEveryTime() {
		assertEquals(900, runs(1000));
	}

	@Test
	void whatIsSlowRestsMostOfTheTime() {
		assertEquals(100, runs(1001));
	}

	@Test
	void comesBackOnceItIsFast() {
		var pause = new Backoff(1000);
		pause.took(5000);
		int waited = 0;
		while (!pause.isOver()) {
			waited++;
		}
		pause.took(10);
		assertTrue(waited > 0 && pause.isOver() && pause.isOver());
	}
}
