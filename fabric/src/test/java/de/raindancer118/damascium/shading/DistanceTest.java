package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class DistanceTest {
	@Test
	void onlyThePlanesDifferFromTheGame() {
		var game = new Matrix4f().perspective(1.2F, 16 / 9F, 0.05F, 768);
		var distance = new Distance();
		distance.lookFar(25, 2048, game);

		assertEquals((2048 + 512) * Math.sqrt(2), distance.far, 0.01);
		assertEquals(new Matrix4f().perspective(1.2F, 16 / 9F, 25, distance.far).toString(), distance.projection.toString());
		assertEquals(-1, distance.projection.transformProject(new Vector3f(0, 0, -25)).z, 1e-4);
		assertEquals(1, distance.projection.transformProject(new Vector3f(0, 0, -distance.far)).z, 1e-4);
	}

	/** Shrimple and Bliss turn depth into blocks that way instead of asking the projection. */
	@Test
	void packsMayTakeFourTimesFarForTheEndOfDepth() {
		assertEquals(8 * 16 * 4, Distance.endOfDepth(8 * 16, 0));
		for (int chunks : new int[] {64, 128, 1024}) {
			int reach = chunks * 16;
			assertEquals(reach * 4, Distance.endOfDepth(reach, reach));
		}
	}

	@Test
	void nothingFarAwayIsCutOff() {
		for (int reach = 32; reach <= 16384; reach *= 2) {
			assertTrue(Distance.endOfDepth(reach, reach) >= (float) ((reach + 512) * Math.sqrt(2)));
		}
	}

	@Test
	void remembersThePictureBefore() {
		var distance = new Distance();
		distance.lookFar(10, 512, new Matrix4f().perspective(1, 1, 0.05F, 100));
		var before = new Matrix4f(distance.projection);
		distance.lookFar(10, 512, new Matrix4f().perspective(1.5F, 1, 0.05F, 100));
		assertEquals(before, distance.previousProjection);
	}
}
