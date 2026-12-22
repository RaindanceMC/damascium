package de.raindancer118.damascium.engine;

/**
 * What only shader packs want to know about a quad, in one number: the block's id plus one in 15 bits, whether it is a
 * liquid, where in the section the block is with 4 bits per axis, and how much light it gives. Read in pack.glsl.
 */
final class Mark {
	private static final int MOST = 0x7FFF;

	private Mark() {
	}

	/** Everything that does not depend on the place. */
	static int of(int id, boolean liquid, int emission) {
		return (id < 0 || id >= MOST ? 0 : id + 1) | (liquid ? 1 << 15 : 0) | emission << 28;
	}

	static int at(int mark, int x, int y, int z) {
		return mark | x << 16 | y << 20 | z << 24;
	}
}
