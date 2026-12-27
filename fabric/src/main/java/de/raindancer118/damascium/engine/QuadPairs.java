package de.raindancer118.damascium.engine;

/**
 * The two sides of a flower's plane or of a lake's surface, stored as one quad that terrain.vsh turns towards the camera. See
 * docs/PROOF.md, lemma 16.
 */
final class QuadPairs {
	static final int NONE = 0;
	/** The second side has the corners of the first in opposite order, but each keeps its place in the texture. */
	static final int FLOWER = 1;
	/** The second side goes around the same corners the other way. */
	static final int WATER = 2;

	private static final int PLACE = 0xFFFF;
	private static final int OPAQUE = 0xFF000000;

	private QuadPairs() {}

	static int kind(int group) {
		if (group == Mesh.TRANSLUCENT) {
			return WATER;
		}
		return group < Mesh.TRANSLUCENT && group >= Quads.SIDES && group % Quads.SIDES == Quads.ANY ? FLOWER : NONE;
	}

	/**
	 * Makes one quad of two if the second is the back of the first.
	 *
	 * @param second where the second one starts, right behind the first
	 * @return whether the second one is not needed any more
	 */
	static boolean join(int[] quads, int second, int kind) {
		int first = second - Quads.INTS;
		for (int i = 0; i < 4; i++) {
			int back = second + i * Quads.CORNER_INTS;
			int place = first + (kind == FLOWER ? 3 - i : 4 - i & 3) * Quads.CORNER_INTS;
			int look = kind == FLOWER ? first + i * Quads.CORNER_INTS : place;
			int color = quads[look + 2];
			if (quads[back] != quads[place] || (quads[back + 1] & PLACE) != (quads[place + 1] & PLACE)
					|| quads[back + 1] >>> 16 != quads[look + 1] >>> 16
					|| quads[back + 2] != color || quads[back + 3] != quads[look + 3] || (color & OPAQUE) != OPAQUE || color == OPAQUE) {
				return false;
			}
		}
		if (!Quads.isFlat(quads, first)) {
			return false;
		}
		for (int at = first + 2; at < second; at += Quads.CORNER_INTS) {
			quads[at] &= ~OPAQUE;
		}
		return true;
	}

	/** Quads nobody can see must not look like a pair. */
	static void disguise(int[] quads, int at) {
		if (isPair(quads, at)) {
			for (int end = at + Quads.INTS, color = at + 2; color < end; color += Quads.CORNER_INTS) {
				quads[color] = 0;
			}
		}
	}

	static boolean isPair(int[] quads, int at) {
		int colors = quads[at + 2] | quads[at + 6] | quads[at + 10] | quads[at + 14];
		return (colors & OPAQUE) == 0 && colors != 0;
	}
}
