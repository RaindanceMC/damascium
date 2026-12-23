package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class CornerTest {
	@Test
	void theSlowestHundredthCounts() {
		var times = new long[1000];
		Arrays.fill(times, 5_000_000);
		assertEquals(200, Corner.slowest(times, 1000));
		Arrays.fill(times, 300, 311, 20_000_000);
		assertEquals(50, Corner.slowest(times, 1000));
		assertEquals(200, Corner.slowest(times, 300));
		assertEquals(0, Corner.slowest(times, 0));
	}
}
