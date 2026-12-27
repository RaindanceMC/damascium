package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class NorthernLightsTest {
	@Test
	void sixNightsOfTenHaveNorthernLights() {
		long nights = LongStream.range(0, 10_000).filter(day -> NorthernLights.strength(day) > 0).count();
		assertEquals(6000, nights, 200);
	}

	@Test
	void everybodySeesTheSameNight() {
		assertEquals(NorthernLights.strength(7), NorthernLights.strength(7));
	}
}
