package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** See docs/proof/horizon.md, 6 and 10. */
class DepthSeamTest {
	private static final float GAME_NEAR = 0.05F;
	/** Of 32 bits, just below 1. */
	private static final double LAST_BIT = 0x1p-24;

	private static float depth(float near, float far, float away) {
		var place = new Matrix4f().perspective(1.2F, 16 / 9F, near, far).transformProject(new Vector3f(0, 0, -away));
		return place.z * 0.5F + 0.5F;
	}

	/** What seam.fsh does. */
	private static float converted(DepthSeam.Change change, float depth) {
		return Math.min((depth * 2 - 1) * change.scale() + change.shift(), 0.9999999F);
	}

	@Test
	void bothDepthsMeanTheSamePlace() {
		for (float far : new float[] {1024, 3620, 24000}) {
			var change = DepthSeam.Change.between(4, far, GAME_NEAR, far);
			for (float away = 8; away < far * 0.9F; away *= 1.3F) {
				assertEquals(1 - GAME_NEAR * (far - away) / (away * (double) (far - GAME_NEAR)),
						converted(change, (float) (far * (away - 4.0) / (away * (far - 4.0)))), 3 * LAST_BIT, away + " of " + far);
			}
		}
	}

	@Test
	void whatLiesBehindSomethingStaysThere() {
		var change = DepthSeam.Change.between(4, 24000, GAME_NEAR, 24000);
		float before = 0;
		for (float away = 5; away < 24000; away += 7) {
			float now = converted(change, depth(4, 24000, away));
			assertTrue(now >= before, () -> "the order changed");
			assertTrue(now < 1, "this is not the sky");
			before = now;
		}
	}

	/** The end of the picture may be another one without a shader pack. */
	@Test
	void theEndsMayDiffer() {
		var change = DepthSeam.Change.between(4, 2048, GAME_NEAR, 512);
		for (float away = 10; away < 500; away += 10) {
			assertEquals(depth(GAME_NEAR, 512, away), converted(change, depth(4, 2048, away)), 8 * LAST_BIT);
		}
	}
}
