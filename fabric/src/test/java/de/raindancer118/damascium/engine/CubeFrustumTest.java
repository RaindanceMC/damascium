package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class CubeFrustumTest {
	private final Random random = new Random(3);

	private float place() {
		return random.nextFloat() * 600 - 300;
	}

	private float inside() {
		return random.nextFloat() * 16 - 8;
	}

	@Test
	void leavesOutNoCubeWithABoxInView() {
		var planes = new Vector4f[6];
		int seen = 0;
		int leftOut = 0;
		for (int look = 0; look < 200; look++) {
			var matrix = new Matrix4f().perspective(1.2F, 1.78F, 0.05F, 400).rotateX(random.nextFloat() * 3 - 1.5F)
					.rotateY(random.nextFloat() * 6.3F);
			for (int i = 0; i < planes.length; i++) {
				planes[i] = matrix.frustumPlane(i, new Vector4f());
			}
			float spare = random.nextBoolean() ? 0 : random.nextFloat() * 20;
			var cubes = new CubeFrustum(planes, spare);
			for (int i = 0; i < 500; i++) {
				float x = place();
				float y = place();
				float z = place();
				float[] ends = {inside(), inside(), inside(), inside(), inside(), inside()};
				boolean isBoxInView = ViewFrustum.touches(planes, planes.length, x + Math.min(ends[0], ends[1]) - spare,
						y + Math.min(ends[2], ends[3]) - spare, z + Math.min(ends[4], ends[5]) - spare,
						x + Math.max(ends[0], ends[1]) + spare, y + Math.max(ends[2], ends[3]) + spare,
						z + Math.max(ends[4], ends[5]) + spare);
				boolean isCubeInView = cubes.touches(x, y, z);
				assertTrue(isCubeInView || !isBoxInView, "cube around " + x + " " + y + " " + z);
				seen += isBoxInView ? 1 : 0;
				leftOut += isCubeInView ? 0 : 1;
			}
		}
		assertTrue(seen > 5000 && leftOut > 50_000, seen + " boxes in view, " + leftOut + " cubes left out");
	}
}
