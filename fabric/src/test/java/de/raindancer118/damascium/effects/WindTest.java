package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WindTest {
	@Test
	void blowsInGustsThatAreNeverTooStrong() {
		float least = Float.MAX_VALUE;
		float most = 0;
		for (int time = 0; time < 20_000; time++) {
			Wind.tick(time, 0, 0);
			float now = Wind.at(100, -300);
			least = Math.min(least, now);
			most = Math.max(most, now);
			assertEquals(1, Math.hypot(Wind.x(), Wind.z()), 1e-5);
		}
		assertTrue(least > 0.05, "calm " + least);
		assertTrue(most < 1.2, "strong " + most);
		assertTrue(most > 3 * least, least + " to " + most);
	}

	@Test
	void changesSoftly() {
		Wind.tick(0, 0, 0);
		float last = Wind.at(0, 0);
		for (int time = 1; time < 20_000; time++) {
			Wind.tick(time, 0, 0);
			float now = Wind.at(0, 0);
			assertTrue(Math.abs(now - last) < 0.1, time + ": " + last + " to " + now);
			last = now;
		}
	}

	@Test
	void aStormIsStronger() {
		for (int time = 0; time < 2000; time++) {
			Wind.tick(time, 1, 1);
		}
		float storm = Wind.force();
		for (int time = 2000; time < 4000; time++) {
			Wind.tick(time, 0, 0);
		}
		assertTrue(storm > 2 * Wind.force());
	}
}
