package de.raindancer118.damascium.engine;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** What the shaders need to know about a view to judge their own rounding errors. See docs/PROOF.md, lemma 2. */
final class CameraPrecision {
	private static final float[] NOT_STRAIGHT = {0, 0};
	private static final float FAR = 1E6F;

	/** See {@link #magnitude(Matrix4f, Matrix4f)}. */
	final float[] magnitude;
	/** See {@link #depthOf(Matrix4f)}. */
	final float[] depthOf;

	CameraPrecision(Matrix4f view, Matrix4f projection) {
		magnitude = magnitude(view, projection);
		depthOf = depthOf(projection);
	}

	/**
	 * The graphics card may take the back of a face for its front if the eye is hardly behind it, because it rounds the corners. That is
	 * less than this many blocks, times the square of the distance, times the sum of one by each side. See docs/PROOF.md, lemma 51.
	 *
	 * @param snap what corners are rounded to, in pixels
	 * @param height of the picture, in pixels
	 * @param scale the second number on the diagonal of the projection
	 */
	static float grazing(float snap, int height, float scale) {
		return 1.25F * (float) Math.sqrt(2) * snap * 2 / (height * scale);
	}

	/**
	 * In a perspective, depth only depends on the distance: z = a w + b.
	 *
	 * @return a and b, or zeros if the projection is something else
	 */
	static float[] depthOf(Matrix4f projection) {
		var p = projection.get(new float[16]);
		int widest = 0;
		for (int column = 1; column < 3; column++) {
			if (Math.abs(p[4 * column + 3]) > Math.abs(p[4 * widest + 3])) {
				widest = column;
			}
		}
		float w = p[4 * widest + 3];
		if (Math.abs(w) < 0.1F) {
			return NOT_STRAIGHT;
		}
		float a = p[4 * widest + 2] / w;
		for (int column = 0; column < 3; column++) {
			if (Math.abs(p[4 * column + 2] - a * p[4 * column + 3]) > 1E-5F) {
				return NOT_STRAIGHT;
			}
		}
		float b = p[14] - a * p[15];
		return b < 0 && a > 0 ? new float[] {a, b} : NOT_STRAIGHT;
	}

	/**
	 * Where all lines of sight meet, seen from the camera. Walking and other shaking moves it away from there.
	 *
	 * @param matrix projection times view
	 */
	static Vector3f eye(Matrix4f matrix) {
		// The one point that lands on x = y = w = 0
		var x = new Vector3f(matrix.m00(), matrix.m10(), matrix.m20());
		var y = new Vector3f(matrix.m01(), matrix.m11(), matrix.m21());
		var w = new Vector3f(matrix.m03(), matrix.m13(), matrix.m23());
		var eye = x.cross(y, new Vector3f());
		float size = eye.dot(w);
		if (Math.abs(size) < 1E-6F) {
			// Parallel lines come from so far behind that it makes no difference
			var depth = new Vector3f(matrix.m02(), matrix.m12(), matrix.m22());
			return eye.normalize(eye.dot(depth) > 0 ? -FAR : FAR);
		}
		return eye.mul(-matrix.m33()).sub(y.cross(w, new Vector3f()).mul(matrix.m30())).sub(w.cross(x, new Vector3f()).mul(matrix.m31()))
				.div(size);
	}

	/** For each coordinate of a point, the most it can add to x, y or w on the screen while the terms still cancel out. */
	static float[] magnitude(Matrix4f view, Matrix4f projection) {
		var p = projection.get(new float[16]);
		var v = view.get(new float[16]);
		var most = new float[4];
		for (int column = 0; column < 4; column++) {
			for (int row : new int[] {0, 1, 3}) {
				float sum = 0;
				for (int k = 0; k < 4; k++) {
					sum += Math.abs(p[4 * k + row]) * Math.abs(v[4 * column + k]);
				}
				most[column] = Math.max(most[column], sum);
			}
		}
		return most;
	}
}
