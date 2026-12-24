package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

class CameraPrecisionTest {
	private final Random random = new Random(1);

	private Matrix4f projection() {
		// Like Minecraft: walking moves and tilts the picture on top of the perspective
		return new Matrix4f()
				.perspective((float) Math.toRadians(30 + random.nextFloat() * 80), 0.5F + random.nextFloat() * 3, 0.05F,
						200 + random.nextFloat() * 4000)
				.translate(random.nextFloat() * 0.1F, random.nextFloat() * 0.1F, 0).rotateZ(random.nextFloat() * 0.05F)
				.rotateX(random.nextFloat() * 0.1F);
	}

	private Matrix4f view() {
		return new Matrix4f().rotateX(random.nextFloat() * 3 - 1.5F).rotateY(random.nextFloat() * 6.3F);
	}

	@Test
	void depthFollowsFromTheDistance() {
		for (int i = 0; i < 1000; i++) {
			var projection = projection();
			var depth = CameraPrecision.depthOf(projection);
			assertTrue(depth[1] < 0);
			var clip = projection.transform(
					new Vector4f(random.nextFloat() * 100 - 50, random.nextFloat() * 100 - 50, -1 - random.nextFloat() * 500, 1));
			assertEquals(clip.z, depth[0] * clip.w + depth[1], 1E-3);
		}
	}

	@Test
	void otherProjectionsAreRecognized() {
		assertArrayEquals(new float[] {0, 0}, CameraPrecision.depthOf(new Matrix4f().ortho(-10, 10, -10, 10, 0.05F, 100)));
	}

	@Test
	void theEyeIsWhereAllLinesMeet() {
		for (int i = 0; i < 1000; i++) {
			var projection = new Matrix4f().perspective(1.2F, 1.8F, 0.05F, 600);
			var view = view();
			float x = random.nextFloat() / 5 - 0.1F;
			float y = random.nextFloat() / 5 - 0.1F;
			float z = random.nextFloat() / 5 - 0.1F;
			// Tilted, then moved: the point (x, y, z) in front of the camera is where the eye ends up
			var moved = projection.rotateZ(0.05F).rotateX(0.1F).translate(-x, -y, -z);
			var eye = CameraPrecision.eye(moved.mul(view, new Matrix4f()));
			var expected = view.transpose(new Matrix4f()).transformPosition(new Vector3f(x, y, z));
			assertEquals(0, expected.distance(eye), 2E-5);
		}
	}

	@Test
	void parallelLinesMeetFarBehind() {
		var view = view();
		var eye = CameraPrecision.eye(new Matrix4f().ortho(-10, 10, -10, 10, 0.05F, 100).mul(view));
		var behind = view.transpose(new Matrix4f()).transformDirection(new Vector3f(0, 0, 1));
		assertTrue(eye.length() > 1E5);
		assertEquals(1, eye.normalize().dot(behind), 1E-5);
	}

	/** The bound of lemma 1 against the exact result, computed with doubles. */
	@Test
	void roundingStaysWithinTheBound() {
		double worst = 0;
		for (int i = 0; i < 200_000; i++) {
			var projection = projection();
			var view = view();
			var most = CameraPrecision.magnitude(view, projection);
			var p = projection.get(new float[16]);
			var v = view.get(new float[16]);
			float[] at = {random.nextFloat() * 1000 - 500, random.nextFloat() * 400 - 200, random.nextFloat() * 1000 - 500, 1};
			double allowed = 0;
			for (int j = 0; j < 4; j++) {
				allowed += most[j] * Math.abs((double) at[j]);
			}
			for (int row : new int[] {0, 1, 3}) {
				float rounded = 0;
				double exact = 0;
				for (int j = 0; j < 4; j++) {
					float entry = 0;
					double exactEntry = 0;
					for (int k = 0; k < 4; k++) {
						entry += p[4 * k + row] * v[4 * j + k];
						exactEntry += (double) p[4 * k + row] * v[4 * j + k];
					}
					rounded += entry * at[j];
					exact += exactEntry * at[j];
				}
				worst = Math.max(worst, Math.abs(rounded - exact) / allowed);
			}
		}
		// Eight operations of the vertex shader, rounded to nearest: 8 half steps
		assertTrue(worst <= 8 * Math.pow(2, -24), "worst " + worst * Math.pow(2, 24) + " half steps");
	}
}
