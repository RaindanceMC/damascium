package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Version;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

/**
 * The two sides of a flower's plane or of a lake's surface, stored as one quad that the shader turns towards the camera. See docs/PROOF.md,
 * lemma 16.
 *
 * <p>All corners of such a quad have the same colour. The first one keeps it, the second one has the brightness in its lowest byte, and no
 * corner has any in the usual place.
 */
final class QuadPairs {
	static final int NONE = 0;
	/** The second side has the corners of the first in opposite order, but each keeps its place in the texture. */
	static final int FLOWER = 1;
	/** The second side goes around the same corners the other way. */
	static final int WATER = 2;

	private static final int PLACE = 0xFFFF;
	private static final int FIRST = 2;
	private static final int SECOND = FIRST + Quads.CORNER_INTS;
	private static final int THIRD = SECOND + Quads.CORNER_INTS;
	private static final int FOURTH = THIRD + Quads.CORNER_INTS;

	private QuadPairs() {}

	/** @return what the shader takes a quad without brightness for */
	static int kind(ChunkSectionLayer layer) {
		return switch (Layer.of(layer)) {
			case Layer.CUTOUT -> FLOWER;
			case Layer.TRANSLUCENT -> WATER;
			default -> NONE;
		};
	}

	static int kind(int group) {
		if (group == Mesh.TRANSLUCENT) {
			return WATER;
		}
		return group >= Quads.SIDES && group < Mesh.TRANSLUCENT && group % Quads.SIDES == Quads.ANY ? FLOWER : NONE;
	}

	/** @return the corner of the first side that is in the same place as this one of the second */
	static int back(int kind, int corner) {
		return (kind == FLOWER ? 3 : Version.BACK) - corner & 3;
	}

	/**
	 * Makes one quad of two if the second is the back of the first.
	 *
	 * @param second where the second one starts, right behind the first
	 * @return whether the second one is not needed any more
	 */
	static boolean join(int[] quads, int second, int kind) {
		int first = second - Quads.INTS;
		int color = quads[first + FIRST];
		if (color >>> 24 == 0) {
			return false;
		}
		for (int i = 0; i < 4; i++) {
			int back = second + i * Quads.CORNER_INTS;
			int place = first + back(kind, i) * Quads.CORNER_INTS;
			int look = kind == FLOWER ? first + i * Quads.CORNER_INTS : place;
			if (quads[back] != quads[place] || (quads[back + 1] & PLACE) != (quads[place + 1] & PLACE)
					|| quads[back + 1] >>> 16 != quads[look + 1] >>> 16
					|| quads[back + 2] != color || quads[look + 2] != color || quads[back + 3] != quads[look + 3]) {
				return false;
			}
		}
		if (!Quads.isFlat(quads, first)) {
			return false;
		}
		quads[first + FIRST] = color & 0xFFFFFF;
		quads[first + SECOND] = color >>> 24;
		quads[first + THIRD] = 0;
		quads[first + FOURTH] = 0;
		return true;
	}

	/** A quad in complete darkness must not look like a pair. It is black, whatever its colour. */
	static void disguise(int[] quads, int at) {
		if (isPair(quads, at)) {
			quads[at + SECOND] = 0;
		}
	}

	static boolean isPair(int[] quads, int at) {
		return (quads[at + FIRST] | quads[at + SECOND] | quads[at + THIRD] | quads[at + FOURTH]) >>> 24 == 0 && quads[at + SECOND] != 0;
	}
}
