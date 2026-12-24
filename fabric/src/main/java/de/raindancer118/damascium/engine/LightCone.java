package de.raindancer118.damascium.engine;

import org.joml.Vector3f;

/**
 * All ways that the light of the sun or moon may take until the next {@link ShadowSearch}: it moves on by up to three degrees until then,
 * so on each axis the light may be a bit faster or slower than now. Lengths are in blocks, distances between sections in sections.
 */
final class LightCone {
	/** Longer than the difference between two directions that are three degrees apart. */
	private static final float SPREAD = 0.055F;
	/** Farther than any world reaches, in sections. */
	private static final int ENDLESS = 1 << 20;
	/** By side, as in Direction. */
	private static final int[] AXIS = {1, 1, 2, 2, 0, 0};

	private final float[] towards = new float[3];
	/** The sides of a section, one bit for each, that the way to the light can go out through, and the way back. */
	int sidesUp;
	int sidesDown;

	/** @param sign -1 for a light on the other side of the world */
	void set(Vector3f light, int sign) {
		sidesUp = 0;
		sidesDown = 0;
		for (int side = 0; side < 6; side++) {
			float along = sign * light.get(AXIS[side]);
			towards[AXIS[side]] = along;
			if ((side % 2 == 0 ? -along : along) > -SPREAD) {
				sidesUp |= 1 << side;
				sidesDown |= 1 << (side ^ 1);
			}
		}
	}

	/** @return how many blocks it takes the light at most to climb by so many sections */
	float wayUp(int sections) {
		float slow = towards[1] - SPREAD;
		return slow <= 0 ? Float.POSITIVE_INFINITY : 16 * sections / slow;
	}

	/** @return how many sections farther along the axis the light can come from on a way of this length, in the direction of the sign */
	int sections(int axis, int sign, float way) {
		float fast = sign * towards[axis] + SPREAD;
		return fast <= 0 ? 0 : (int) Math.min(ENDLESS, Math.ceil(fast * way / 16));
	}

	/**
	 * @param x and y and z how many sections away from the camera's, which may already be next door
	 * @return how much closer to the light than the camera something in that section can be
	 */
	float closest(int x, int y, int z) {
		return closest(0, x) + closest(1, y) + closest(2, z);
	}

	private float closest(int axis, int away) {
		float low = 16 * away - 32;
		float high = 16 * away + 32;
		float slow = towards[axis] - SPREAD;
		float fast = towards[axis] + SPREAD;
		return Math.max(Math.max(slow * low, slow * high), Math.max(fast * low, fast * high));
	}

	/** @return whether light through the section this many further can fall into the one where the way began */
	boolean isOnTheWay(int x, int y, int z) {
		float least = 0;
		float most = Float.MAX_VALUE;
		for (int axis = 0; axis < 3; axis++) {
			int away = 16 * (axis == 0 ? x : axis == 1 ? y : z);
			float fast = towards[axis] + SPREAD;
			float slow = towards[axis] - SPREAD;
			// After a way of t the place is between slow * t and fast * t, and has to touch the box somewhere from away - 16 to away + 16
			if (fast > 0) {
				least = Math.max(least, (away - 16) / fast);
			} else if (away > 16) {
				return false;
			} else if (fast < 0) {
				most = Math.min(most, (away - 16) / fast);
			}
			if (slow < 0) {
				least = Math.max(least, (away + 16) / slow);
			} else if (away < -16) {
				return false;
			} else if (slow > 0) {
				most = Math.min(most, (away + 16) / slow);
			}
		}
		return least <= most + 0.01F;
	}
}
