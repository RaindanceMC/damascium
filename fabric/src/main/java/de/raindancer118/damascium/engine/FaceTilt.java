package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.joml.Vector3f;

/**
 * How far the programs of a shader pack turn the faces of blocks, for each opaque layer. While they draw, a few of the quads that they move
 * write down where their corners were and where the pack has put them. A side of a section can only be left out if none of its faces may
 * have been turned towards the camera. See docs/PROOF.md, lemma 41.
 */
final class FaceTilt {
	/** So many quads of each layer can write in one frame. These two are in feedback.glsl as well. */
	static final int PLACES = 64;
	static final int QUADS = Layer.OPAQUE * PLACES;
	/** Only one of so many may ask for a place at a time, so that all of them get their turn. */
	static final int KINDS = 16;
	/**
	 * The place before and the one after, each with the name of its quad: the last bits of the number of the frame, then that of the quad,
	 * and in the last two bits one more than the layer.
	 */
	private static final int PLACE_BYTES = 16;
	static final int CORNER_BYTES = 2 * PLACE_BYTES;
	static final int QUAD_BYTES = 4 * CORNER_BYTES;
	static final int BYTES = QUADS * QUAD_BYTES;

	/**
	 * So many faces that were moved have to be seen before anything is known about a layer, in answers of all kinds of quads. Those next to
	 * each other often look the same way.
	 */
	private static final int ENOUGH = 256;
	/** Or so many answers since it was drawn first. By then those have had three turns, however few there are. */
	static final int PATIENCE = 3 * KINDS;
	/** Allow for more than what was seen. */
	private static final float MARGIN = 1.5F;
	/** What both ends of a block may differ by if none of them asks, because it was moved by less than half of that. */
	private static final float UNSEEN = 1F / 256;
	private static final float ANY = 1E6F;
	private static final float SLANTED = -1;
	/** Half of the smallest step between two corners, see {@link Quads#position}. */
	private static final float SAME_PLACE = 1F / 4096;

	private final float[] most = new float[Layer.OPAQUE];
	private final int[] seen = new int[Layer.OPAQUE];
	private final int[] answers = new int[Layer.OPAQUE];
	private boolean isUnknown;

	/**
	 * Forgets what was seen.
	 * @param reshapes see {@link CornerFeedback#restart}
	 */
	void restart(boolean reshapes) {
		isUnknown = reshapes;
		Arrays.fill(most, 0);
		Arrays.fill(seen, 0);
		Arrays.fill(answers, 0);
	}

	/** @return the largest that a face of the layer may have. The part of its normal beside the old one, per part along it. */
	float of(int layer) {
		boolean isKnown = seen[layer] >= ENOUGH && answers[layer] > KINDS || answers[layer] >= PATIENCE;
		return isUnknown || !isKnown ? ANY : expected(layer);
	}

	private float expected(int layer) {
		return Math.min(MARGIN * most[layer] + UNSEEN, ANY);
	}

	/**
	 * @param samples what the quads have written, zeros where none did
	 * @param shown a bit for each layer of which anything was drawn
	 */
	void read(ByteBuffer samples, int shown) {
		for (int layer = 0; layer < answers.length; layer++) {
			answers[layer] = Math.min(answers[layer] + (shown >> layer & 1), PATIENCE);
		}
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
				count(layer, tilt);
			}
		}
	}

	private void count(int layer, float tilt) {
		if (tilt > expected(layer)) {
			// Something new came into view, there may be more of it
			seen[layer] = 0;
			answers[layer] = 0;
		}
		most[layer] = Math.max(most[layer], tilt);
		seen[layer]++;
	}

	/** One corner may be from an earlier frame, or from the quad that had the place then. */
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
