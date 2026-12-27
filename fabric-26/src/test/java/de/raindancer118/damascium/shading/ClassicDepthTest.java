package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class ClassicDepthTest {
	private static final float NEAR = 0.05F;

	/** Some packs ask the projection how far away a depth is, others know where Minecraft's planes are (Shrimple, Bliss). */
	@Test
	void bothWaysToTurnDepthIntoBlocksAgree() {
		for (int chunks : new int[] {2, 10, 32, 128}) {
			float end = Distance.endOfDepth(chunks * 16, 0);
			// As Projection.getMatrix does it, where near and far have changed places
			var classic = ClassicDepth.classic(new Matrix4f().setPerspective(1.2F, 16 / 9F, end, NEAR, true));
			var back = classic.invert(new Matrix4f());
			for (float away = 1; away < end; away *= 1.7F) {
				float depth = classic.transformProject(new Vector3f(0, 0, -away)).z;
				double known = 2.0 * NEAR * end / (end + NEAR - (double) depth * (end - NEAR));
				double asked = -back.transformProject(new Vector3f(0, 0, depth)).z;
				// So near 1, floats are that far apart
				double step = away * away / NEAR * 4e-7 + 1e-3 * away;
				assertEquals(away, known, step, "with four times far");
				assertEquals(known, asked, step, "with the projection");
			}
		}
	}
}
