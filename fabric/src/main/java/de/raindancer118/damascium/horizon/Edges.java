package de.raindancer118.damascium.horizon;

/**
 * Which of the eight blocks around the one in front of a face are solid, a bit for each. Where that is one block after the other along an
 * edge, many faces become one and still are as dark at each corner as in Minecraft. See docs/proof/horizon.md, 5, and farDarkness in
 * edges.glsl.
 */
final class Edges {
	static final int BITS = 8;
	static final int ALL = (1 << BITS) - 1;

	// At the lower and the upper end of the first axis, then of the second one
	static final int LEFT = 1;
	static final int RIGHT = 1 << 1;
	static final int BELOW = 1 << 2;
	static final int ABOVE = 1 << 3;
	static final int LEFT_BELOW = 1 << 4;
	static final int RIGHT_BELOW = 1 << 5;
	static final int LEFT_ABOVE = 1 << 6;
	static final int RIGHT_ABOVE = 1 << 7;

	private static final int ALL_RIGHT = RIGHT | RIGHT_BELOW | RIGHT_ABOVE;
	private static final int ALL_ABOVE = ABOVE | LEFT_ABOVE | RIGHT_ABOVE;

	private Edges() {}

	/** What is across a corner does not count between two solid ones, Minecraft takes the corner for closed then. */
	static int of(boolean left, boolean right, boolean below, boolean above, boolean leftBelow, boolean rightBelow, boolean leftAbove,
			boolean rightAbove) {
		return (left ? LEFT : 0) | (right ? RIGHT : 0) | (below ? BELOW : 0) | (above ? ABOVE : 0)
				| (leftBelow || left && below ? LEFT_BELOW : 0) | (rightBelow || right && below ? RIGHT_BELOW : 0)
				| (leftAbove || left && above ? LEFT_ABOVE : 0) | (rightAbove || right && above ? RIGHT_ABOVE : 0);
	}

	/** @return whether the face at the right of another one can become one with it */
	static boolean goOn(int left, int right) {
		return ((left ^ right) & (BELOW | ABOVE)) == 0 && (left & RIGHT) == 0 && (right & LEFT) == 0;
	}

	/** @return the edges of a row of faces that {@link #goOn} from the first to the last one */
	static int beside(int first, int last) {
		return first & ~ALL_RIGHT | last & ALL_RIGHT;
	}

	/** @return whether a row above another one can become one with it, if both are as long */
	static boolean goOnAbove(int below, int above) {
		return ((below ^ above) & (LEFT | RIGHT)) == 0 && (below & ABOVE) == 0 && (above & BELOW) == 0;
	}

	/** @return the edges of all rows from the first to the last one */
	static int above(int first, int last) {
		return first & ~ALL_ABOVE | last & ALL_ABOVE;
	}
}
