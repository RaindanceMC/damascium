package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.joml.Vector3f;

/**
 * How far the programs of a shader pack turn the faces of blocks, for each opaque layer. While they draw, a few quads in each frame write
 * down where their corners were and where the pack has put them. A side of a section can only be left out if none of its faces may have
 * been turned towards the camera. See docs/PROOF.md, lemma 41.
 */
final class FaceTilt {
	/** One quad of so many writes in each frame. A prime number, so that it meets all kinds of them. The same is in pack.glsl. */
	static final int SPACING = 8191;
	/** How many can write in one frame. */
	static final int QUADS = 256;
	/** The place before and the one after, each with the name of its quad: the number, and in the last two bits one more than the layer. */
	private static final int PLACE_BYTES = 16;
	static final int CORNER_BYTES = 2 * PLACE_BYTES;
	static final int QUAD_BYTES = 4 * CORNER_BYTES;
	static final int BYTES = QUADS * QUAD_BYTES;

	/** So many faces of a layer have to be seen before anything is known about it. */
	private static final int ENOUGH = 256;
	/** Allow for more than what was seen, and for rounding. */
	private static final float MARGIN = 1.5F;
	private static final float ROUNDING = 1E-3F;
	private static final float ANY = 1E6F;
	private static final float SLANTED = -1;
	/** Half of the smallest step between two corners, see {@link Quads#position}. */
	private static final float SAME_PLACE = 1F / 4096;

	private final float[] most = new float[Layer.OPAQUE];
	private final int[] seen = new int[Layer.OPAQUE];
	private boolean isUnknown;

	/**
	 * Forgets what was seen.
	 * @param reshapes see {@link CornerFeedback#restart}
	 */
	void restart(boolean reshapes) {
		isUnknown = reshapes;
		Arrays.fill(most, 0);
		Arrays.fill(seen, 0);
	}

	/** @return the largest that a face of the layer may have. The part of its normal beside the old one, per part along it. */
	float of(int layer) {
		return isUnknown || seen[layer] < ENOUGH ? ANY : Math.min(MARGIN * most[layer] + ROUNDING, ANY);
	}

	/** @param samples what the quads have written, zeros where none did */
	void read(ByteBuffer samples) {
		var before = new Vector3f[] {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
		var after = new Vector3f[] {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
		for (int start = 0; start < BYTES; start += QUAD_BYTES) {
			int layer = (samples.getInt(start + PLACE_BYTES - Integer.BYTES) & 3) - 1;
			if (layer < 0 || !isOneQuad(samples, start)) {
				continue;
			}
			for (int i = 0; i < 4; i++) {
				before[i].set(start + i * CORNER_BYTES, samples);
				after[i].set(start + i * CORNER_BYTES + PLACE_BYTES, samples);
			}
			float tilt = of(before, after);
			if (tilt != SLANTED) {
				most[layer] = Math.max(most[layer], tilt);
				seen[layer]++;
			}
		}
	}

	/** Two that wanted the same place may have written over each other. */
	private static boolean isOneQuad(ByteBuffer samples, int start) {
		int first = start + PLACE_BYTES - Integer.BYTES;
		int name = samples.getInt(first);
		for (int at = first; at < start + QUAD_BYTES; at += PLACE_BYTES) {
			if (samples.getInt(at) != name) {
				return false;
			}
		}
		return true;
	}

	/**
	 * @return how far the face was turned, infinite if all around, or {@link #SLANTED} if it did not lie along the grid in the first place,
	 * like the surface of lava that flows down
	 */
	static float of(Vector3f[] before, Vector3f[] after) {
		// The sum of both halves, one of them may have no size
		var normal = normal(before, 0).add(normal(before, 2));
		int axis = normal.maxComponent();
		float sign = Math.signum(normal.get(axis));
		if (sign == 0 || !isFlat(before, axis)) {
			return SLANTED;
		}
		return Math.max(tilt(before, after, 0, axis, sign), tilt(before, after, 2, axis, sign));
	}

	private static boolean isFlat(Vector3f[] corners, int axis) {
		float place = corners[0].get(axis);
		for (var corner : corners) {
			if (Math.abs(corner.get(axis) - place) > SAME_PLACE) {
				return false;
			}
		}
		return true;
	}

	/** @param first the corner at which this half of the face begins, 0 or 2 */
	private static float tilt(Vector3f[] before, Vector3f[] after, int first, int axis, float sign) {
		if (Math.abs(normal(before, first).get(axis)) < SAME_PLACE * SAME_PLACE) {
			return 0;
		}
		var normal = normal(after, first);
		float along = sign * normal.get(axis);
		float beside = Math.max(Math.abs(normal.get((axis + 1) % 3)), Math.abs(normal.get((axis + 2) % 3)));
		return along > 0 ? beside / along : Float.POSITIVE_INFINITY;
	}

	private static Vector3f normal(Vector3f[] corners, int first) {
		var a = corners[first];
		var c = corners[(first + 2) % 4];
		return corners[first + 1].sub(a, new Vector3f()).cross(c.x - a.x, c.y - a.y, c.z - a.z);
	}
}
