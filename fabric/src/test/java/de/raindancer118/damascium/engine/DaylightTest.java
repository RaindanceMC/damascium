package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class DaylightTest {
	private final Daylight light = new Daylight();

	@Test
	void theLightAlwaysComesFromAbove() {
		for (int i = 0; i < 1000; i++) {
			light.set((float) (2 * Math.PI * i / 1000), 1, 0);
			assertTrue(light.at.y >= 0);
			assertEquals(1, light.at.length(), 1e-4);
		}
	}

	@Test
	void theSunRisesInTheEast() {
		light.set((float) (2 * Math.PI * 0.8), 1, 0);
		assertFalse(light.isNight);
		assertTrue(light.at.x > 0);
	}

	/** The moon is exactly opposite, so without a gap between them the light would jump from one side to the other. */
	@Test
	void nothingJumpsWhenTheMoonTakesOver() {
		var before = new Daylight();
		before.set((float) (Math.PI / 2 - 1e-4), 1, 0);
		light.set((float) (Math.PI / 2 + 1e-4), 1, 0);
		assertEquals(0, before.color.length(), 1e-3);
		assertEquals(0, light.color.length(), 1e-3);
		assertEquals(0, new Vector3f(before.shade).sub(light.shade).length(), 0.02);
		assertEquals(0, new Vector3f(before.tint).sub(light.tint).length(), 0.02);
	}

	/** An option that makes nights brighter than Minecraft has them would be an advantage. */
	@Test
	void nightsAreNotBrighter() {
		for (int i = 0; i <= 100; i++) {
			light.set((float) (Math.PI / 2 + Math.PI * i / 100), 1, 0);
			for (int c = 0; c < 3; c++) {
				float most = (light.shade.get(c) + light.color.get(c)) * light.tint.get(c);
				assertTrue(most < 1.3F, i + ": " + most);
			}
			float grey = 0.21F * (light.shade.x + light.color.x) * light.tint.x + 0.72F * (light.shade.y + light.color.y) * light.tint.y
					+ 0.07F * (light.shade.z + light.color.z) * light.tint.z;
			assertTrue(grey <= 1.06F, i + ": " + grey);
		}
	}

	@Test
	void rainTakesTheSunAway() {
		light.set(0, 1, 1);
		assertTrue(light.color.x < 0.1F);
	}
}
