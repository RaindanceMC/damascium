package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Lemma 50. */
class GpuCounterTest {
	/** Far more than ever wait for the card. */
	private static final int WAITING = 100;

	@Test
	void numbersCountOnWhereTheyBeginAgain() {
		long far = 1L << 40;
		for (long start : new long[] {0, far}) {
			for (long number = start; number < start + 3 * GpuCounter.NUMBERS; number++) {
				int written = (int) (number % GpuCounter.NUMBERS);
				for (int i = 0; i < WAITING; i++) {
					assertTrue(GpuCounter.isAt(written, number - i));
					assertFalse(GpuCounter.isAt(written, number + 1 + i));
				}
			}
		}
	}

	@Test
	void nothingIsDoneInTheBeginning() {
		assertTrue(GpuCounter.isAt(0, 0));
		assertFalse(GpuCounter.isAt(0, 1));
	}
}
