package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class ShadowVolumeTest {
	private final Random random = new Random(5);

	private Vector3f direction() {
		return new Vector3f((float) random.nextGaussian(), (float) random.nextGaussian(), (float) random.nextGaussian()).normalize();
	}

	@Test
	void keepsWhateverStandsBetweenAViewedPlaceAndTheLight() {
		int spared = 0;
		for (int round = 0; round < 500; round++) {
			var view = new Matrix4f().perspective(1.2F, 1.8F, 0.05F, 512).lookAlong(direction(), new Vector3f(0, 1, 0));
			var back = view.invert(new Matrix4f());
			var light = direction();
			var planes = ShadowVolume.planes(view, light);
			assertTrue(planes.length <= ShadowVolume.MOST);
			for (int i = 0; i < 100; i++) {
				var seen = back.transformProject(random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1,
						1 - random.nextFloat() * random.nextFloat() * 0.1F, new Vector3f());
				if (!(seen.length() < 600)) {
					continue;
				}
				var caster = new Vector3f(light).mul(random.nextFloat() * 300).add(seen);
				assertTrue(isInside(planes, caster), () -> "lost " + caster);
				spared += isInside(planes, direction().mul(200)) ? 0 : 1;
			}
		}
		assertTrue(spared > 20_000, "hardly leaves anything out: " + spared);
	}

	/** Lemma 41 with an eye as far away as the light. */
	@Test
	void sidesThatAPackTurnsTowardsTheLightAreLit() {
		int dark = 0;
		for (int i = 0; i < 100_000; i++) {
			var light = direction();
			float tilt = random.nextFloat() * 0.3F;
			int lit = ShadowVolume.sides(light, tilt);
			var normal = new Vector3f((2 * random.nextFloat() - 1) * tilt, 1, (2 * random.nextFloat() - 1) * tilt);
			if ((lit >> Quads.UP & 1) == 0) {
				dark++;
				assertTrue(normal.dot(light) <= 0, () -> "light from " + light + " falls on " + normal);
			}
			if ((lit >> Quads.DOWN & 1) == 0) {
				assertTrue(normal.negate().dot(light) <= 0, () -> "light from " + light + " falls on " + normal);
			}
		}
		assertTrue(dark > 20_000, "hardly leaves out a side: " + dark);
		assertEquals(127, ShadowVolume.sides(direction(), Float.POSITIVE_INFINITY));
	}

	private static boolean isInside(Vector4f[] planes, Vector3f point) {
		for (var plane : planes) {
			if (plane.x * point.x + plane.y * point.y + plane.z * point.z + plane.w < -0.03F) {
				return false;
			}
		}
		return true;
	}
}
