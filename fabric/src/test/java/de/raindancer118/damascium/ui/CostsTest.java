package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class CostsTest {
	private static double[] parts(Random random, double millis, double noise) {
		return random.doubles(6).map(value -> millis + (value - 0.5) * 2 * noise).toArray();
	}

	@Test
	void whatIsThereIsFound() {
		var random = new Random(1);
		for (int i = 0; i < 100; i++) {
			assertEquals(0.1, Costs.difference(parts(random, 2, 0.01), parts(random, 2.1, 0.01), parts(random, 2, 0.01)), 0.02);
			assertEquals(0, Costs.difference(parts(random, 2, 0.01), parts(random, 1.9, 0.01), parts(random, 2, 0.01)));
		}
	}

	/** Twice the same thing is never exactly the same time, and nobody should read a number into that. */
	@Test
	void chanceIsNoResult() {
		var random = new Random(2);
		int found = 0;
		for (int i = 0; i < 1000; i++) {
			found += Costs.difference(parts(random, 2, 0.2), parts(random, 2, 0.2), parts(random, 2, 0.2)) == 0 ? 0 : 1;
		}
		assertTrue(found < 60, found + " of 1000");
		assertEquals(0, Costs.difference(new double[] {2, 2, 2}, new double[] {2.004, 2.004, 2.004}, new double[] {2, 2, 2}));
		assertEquals(0, Costs.difference(new double[] {8, 8, 8}, new double[] {8.05, 8.05, 8.05}, new double[] {8, 8, 8}));
	}

	@Test
	void aHitchIsNoEffect() {
		assertEquals(0,
				Costs.difference(new double[] {2, 2.01, 1.99, 2, 2}, new double[] {2, 2.01, 9, 1.99, 2}, new double[] {2, 2, 2, 2, 2}));
	}

	@Test
	void aCardThatGetsSlowerIsNoEffect() {
		assertEquals(0, Costs.difference(new double[] {2, 2, 2}, new double[] {2.1, 2.1, 2.1}, new double[] {2.2, 2.2, 2.2}));
		assertEquals(0.3, Costs.difference(new double[] {2, 2, 2}, new double[] {2.4, 2.4, 2.4}, new double[] {2.2, 2.2, 2.2}), 1e-9);
	}

	@Test
	void withoutFramesThereIsNothingToSay() {
		assertEquals(0, Costs.difference(new double[0], new double[] {1, 2, 3}, new double[] {1, 2, 3}));
	}
}
