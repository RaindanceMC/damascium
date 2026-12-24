package de.raindancer118.damascium.engine;

import org.joml.Vector3f;

/**
 * The sun or the moon of a shader pack: where its light comes from, and what has to be on its shadow map.
 *
 * @param towards of length 1
 * @param reach how many blocks away from the camera along each axis a section on the map may begin
 * @param depth how many blocks something on the map may be closer to the light than the camera
 * @param close how many blocks away from the camera along each axis everything is on the map, whether it throws a shadow or not. 0 if only
 * shadows matter
 */
record ShadowLight(Vector3f towards, float reach, float depth, float close) {
	/** The cosines of three degrees and of a bit less. */
	private static final float SAME = 0.99863F;
	private static final float ALMOST_SAME = 0.9991F;
	/** This close to the horizon the other one of sun and moon may take over, which is just across. */
	private static final float LOW = 0.12F;
	/** A section counts as this much larger on each side, as with Iris and Sodium. The same is in cull.csh. */
	private static final float MARGIN = 1.125F;

	/** @return how many sections there may be along each axis between the camera's and one that begins this many blocks away */
	static int sections(float reach) {
		return (int) Math.ceil((reach + MARGIN) / 16);
	}

	/** The camera may already be next door. */
	int most() {
		return sections(reach) + 1;
	}

	/** Up to here sections are on the map for certain, from wherever in its own section the camera looks. */
	int sure() {
		return sections(reach) - 1;
	}

	boolean isLow() {
		return Math.abs(towards.y) < LOW;
	}

	/** @return whether whatever was found for this one is still right */
	boolean holdsFor(ShadowLight now) {
		return isAlike(now) && isWithin(now, SAME);
	}

	/** @return whether it is time to look again, long before it does not hold any more */
	boolean isOld(ShadowLight now) {
		return !isAlike(now) || !isWithin(now, ALMOST_SAME);
	}

	private boolean isAlike(ShadowLight now) {
		return now != null && reach == now.reach && depth == now.depth && close == now.close;
	}

	private boolean isWithin(ShadowLight now, float cosine) {
		float along = towards.dot(now.towards);
		return along > cosine || isLow() && along < -cosine;
	}
}
