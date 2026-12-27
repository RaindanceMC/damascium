package de.raindancer118.damascium.engine;

import org.joml.Vector4f;

/**
 * Whether the cube of a section reaches into a view. For cubes of the same size that takes a third of the arithmetic of a box. See
 * docs/PROOF.md, lemma 14.
 */
final class CubeFrustum {
	private static final int NUMBERS = 4;

	/** For each plane its normal, and the least distance along it from the camera to the middle of a cube that still touches. */
	private final float[] planes;

	/** @param spare how many blocks something may reach out of its cube */
	CubeFrustum(Vector4f[] planes, float spare) {
		this.planes = new float[planes.length * NUMBERS];
		for (int i = 0; i < planes.length; i++) {
			var plane = planes[i];
			this.planes[i * NUMBERS] = plane.x;
			this.planes[i * NUMBERS + 1] = plane.y;
			this.planes[i * NUMBERS + 2] = plane.z;
			this.planes[i * NUMBERS + 3] = ViewFrustum.MARGIN - plane.w
					- (8 + spare) * (Math.abs(plane.x) + Math.abs(plane.y) + Math.abs(plane.z));
		}
	}

	/** @param x of the middle, from the camera */
	boolean touches(float x, float y, float z) {
		for (int at = 0; at < planes.length; at += NUMBERS) {
			if (planes[at] * x + planes[at + 1] * y + planes[at + 2] * z < planes[at + 3]) {
				return false;
			}
		}
		return true;
	}
}
