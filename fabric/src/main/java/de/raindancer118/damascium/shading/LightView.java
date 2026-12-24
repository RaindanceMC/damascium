package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.Directives;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Where the sun or the moon looks at the world from.
 *
 * <p>The matrices are those of Iris (ShadowMatrices, LGPL-3.0, https://github.com/IrisShaders/Iris), so that a pack finds everything where
 * it expects it.
 */
final class LightView {
	private static final float PERSPECTIVE_NEAR = -100.05F;
	private static final float PERSPECTIVE_FAR = 156;

	private LightView() {}

	/** @param sunAngle 0 at sunrise, 0.25 at noon */
	static float shadowAngle(float sunAngle) {
		return sunAngle <= 0.5F ? sunAngle : sunAngle - 0.5F;
	}

	/** Turns the world so that the light looks along z. x, y and z are where the camera is. */
	static Matrix4f view(Directives directives, float sunAngle, double x, double y, double z) {
		float shadowAngle = shadowAngle(sunAngle);
		float skyAngle = shadowAngle < 0.25F ? shadowAngle + 0.75F : shadowAngle - 0.25F;
		var view = new Matrix4f().rotateX(radians(90)).rotateZ(radians(skyAngle * -360)).rotateX(radians(directives.sunPathRotation));
		float grid = directives.shadowIntervalSize;
		// The map only moves in steps, or the edges of all shadows would flicker with each step of the player
		return grid == 0 ? view : view.translate((float) x % grid - grid / 2, (float) y % grid - grid / 2, (float) z % grid - grid / 2);
	}

	/** What of the world is on the map. Some packs want an angle of view, all others the same direction everywhere. */
	static Matrix4f projection(Directives directives) {
		if (directives.shadowFov > 0) {
			float scale = (float) (1 / Math.tan(Math.toRadians(directives.shadowFov) * 0.5));
			return new Matrix4f(scale, 0, 0, 0, 0, scale, 0, 0,
					0, 0, (PERSPECTIVE_FAR + PERSPECTIVE_NEAR) / (PERSPECTIVE_NEAR - PERSPECTIVE_FAR), -1,
					0, 0, 2 * PERSPECTIVE_FAR * PERSPECTIVE_NEAR / (PERSPECTIVE_NEAR - PERSPECTIVE_FAR), 1);
		}
		return new Matrix4f().setOrthoSymmetric(directives.shadowDistance * 2, directives.shadowDistance * 2, directives.shadowNear,
				directives.shadowFar);
	}

	/** Where the sun stands in the given view, and with a negative distance the moon. */
	static Vector3f place(Matrix4f view, float sunPathRotation, float skyAngle, float distance) {
		return new Matrix4f(view).rotateY(radians(-90)).rotateZ(radians(sunPathRotation)).rotateX(radians(skyAngle * 360))
				.transformDirection(new Vector3f(0, distance, 0));
	}

	private static float radians(float degrees) {
		return degrees * (float) (Math.PI / 180);
	}
}
