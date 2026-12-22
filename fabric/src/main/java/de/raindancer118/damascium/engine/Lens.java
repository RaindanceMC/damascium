package de.raindancer118.damascium.engine;

import org.joml.Matrix4f;

/** What the shaders need to know about the camera to judge their own rounding errors. See docs/PROOF.md. */
final class Lens {
	private static final float[] NOT_STRAIGHT = {0, 0};

	private Lens() {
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
		return b < 0 && a > 0 ? new float[]{a, b} : NOT_STRAIGHT;
	}

	/** For each coordinate of a point, the most it can add to x, y or w on the screen while the terms still cancel out. */
	static float[] magnitude(Matrix4f view, Matrix4f projection) {
		var p = projection.get(new float[16]);
		var v = view.get(new float[16]);
		var most = new float[4];
		for (int column = 0; column < 4; column++) {
			for (int row : new int[]{0, 1, 3}) {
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
