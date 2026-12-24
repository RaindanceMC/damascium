package de.raindancer118.damascium.engine;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Where things have to be to throw a shadow onto something in view: in view, or from there towards the light. See docs/PROOF.md, lemma 6.
 */
final class ShadowVolume {
	/** Six of the view, and one for each pair of a kept and a dropped one. */
	static final int MOST = 15;

	private ShadowVolume() {}

	/**
	 * @param light from anything to the light
	 * @return planes with their inner side positive
	 */
	static Vector4f[] planes(Matrix4f viewProjection, Vector3f light) {
		List<Vector4f> kept = new ArrayList<>();
		List<Vector4f> dropped = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			var plane = viewProjection.frustumPlane(i, new Vector4f());
			(towards(plane, light) >= 0 ? kept : dropped).add(plane);
		}
		var all = new ArrayList<>(kept);
		for (var a : kept) {
			for (var b : dropped) {
				var edge = new Vector4f(a).mul(-towards(b, light)).add(new Vector4f(b).mul(towards(a, light)));
				float length = (float) Math.sqrt(edge.x * edge.x + edge.y * edge.y + edge.z * edge.z);
				if (length > 1E-4F) {
					all.add(edge.div(length));
				}
			}
		}
		return all.toArray(new Vector4f[0]);
	}

	/**
	 * @param tilt how far faces may be turned, see {@link FaceTilt}
	 * @return one bit per side of {@link Quads} that the light can fall on
	 */
	static int sides(Vector3f light, float tilt) {
		int lit = 1 << Quads.ANY;
		float[] along = {light.y, light.x, light.z};
		float all = Math.abs(light.x) + Math.abs(light.y) + Math.abs(light.z);
		for (int axis = 0; axis < 3; axis++) {
			// Those that are lit from the edge count as well, rounding could go either way
			float edge = 1E-3F + tilt * (all - Math.abs(along[axis]));
			lit |= along[axis] < edge ? 1 << axis : 0;
			lit |= along[axis] > -edge ? 1 << new int[] {Quads.UP, Quads.EAST, Quads.SOUTH}[axis] : 0;
		}
		return lit;
	}

	private static float towards(Vector4f plane, Vector3f light) {
		return plane.x * light.x + plane.y * light.y + plane.z * light.z;
	}
}
