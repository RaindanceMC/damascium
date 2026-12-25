package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class OverheadTest {
	@Test
	void sixNightsOfTenHaveNorthernLights() {
		long nights = LongStream.range(0, 10_000).filter(day -> Overhead.strength(day) > 0).count();
		assertEquals(6000, nights, 200);
	}

	@Test
	void everybodySeesTheSameNight() {
		assertEquals(Overhead.strength(7), Overhead.strength(7));
	}
}
