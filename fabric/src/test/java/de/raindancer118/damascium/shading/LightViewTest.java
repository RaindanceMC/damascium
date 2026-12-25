package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.shaders.Directives;
import org.joml.FrustumIntersection;
import org.junit.jupiter.api.Test;

class LightViewTest {
	private static final float NOON = 0.25F;
	private static final float AFTERNOON = 0.375F;

	private final Directives directives = new Directives();

	private FrustumIntersection map(float sunAngle) {
		return LightView.map(LightView.projection(directives), LightView.view(directives, sunAngle, 0, 0, 0));
	}

	private static boolean isOnMap(FrustumIntersection map, float x, float y, float z) {
		return map.testAab(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
	}

	@Test
	void whatIsBesideTheMapIsLeftOut() {
		float reach = directives.shadowDistance;
		var map = map(NOON);
		assertTrue(isOnMap(map, 0, 0, 0));
		assertTrue(isOnMap(map, reach, 0, -reach));
		assertFalse(isOnMap(map, 1.5F * reach, 0, 0));
		assertFalse(isOnMap(map, 0, 0, -1.5F * reach));
	}

	@Test
	void howFarAwayTheLightIsDoesNotMatter() {
		// Packs squeeze the depth to get more on their map
		assertTrue(isOnMap(map(NOON), 0, 5000, 0));
		assertTrue(isOnMap(map(NOON), 0, -5000, 0));
		// Low light comes from far beside what it shines on
		var map = map(AFTERNOON);
		assertTrue(isOnMap(map, 3000, 3000, 0) || isOnMap(map, -3000, 3000, 0));
		assertFalse(isOnMap(map, 3000, 3000, 0) && isOnMap(map, -3000, 3000, 0));
	}

	@Test
	void lightWithAnAngleReachesEverything() {
		directives.shadowFov = 90;
		assertNull(map(NOON));
	}
}
