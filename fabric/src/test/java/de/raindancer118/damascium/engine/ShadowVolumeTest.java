package de.raindancer118.damascium.engine;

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

	private static boolean isInside(Vector4f[] planes, Vector3f point) {
		for (var plane : planes) {
			if (plane.x * point.x + plane.y * point.y + plane.z * point.z + plane.w < -0.03F) {
				return false;
			}
		}
		return true;
	}
}
