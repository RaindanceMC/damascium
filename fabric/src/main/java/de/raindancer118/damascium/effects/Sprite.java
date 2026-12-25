package de.raindancer118.damascium.effects;

/** Where the pictures of tools/effects/sprites.py are, packed as four numbers of 16 bits: left, top, right, bottom. */
final class Sprite {
	private static final int SHEET = 128;

	static final long[] BROAD = {small(0, 0), small(1, 0), small(2, 0)};
	static final long[] NEEDLES = {small(3, 0), small(4, 0)};
	static final long[] PETALS = {small(5, 0), small(6, 0)};
	static final long[] SLIM = {small(7, 0)};
	static final long MOTE = small(0, 1);
	static final long SPARK = small(2, 1);
	static final long DROP = small(3, 1);
	static final long[] GLINT = {small(5, 1), small(6, 1), small(7, 1)};
	/** The wings from up to down. */
	static final long[] MOTH = {small(0, 2), small(1, 2), small(2, 2)};
	static final long[] SPLASH = {small(4, 2), small(5, 2), small(6, 2), small(7, 2)};
	static final long[] RING = {place(0, 24, 16, 16), place(16, 24, 16, 16), place(32, 24, 16, 16), place(48, 24, 16, 16)};
	static final long WAVE = place(0, 48, 32, 32);
	static final long[] CLOUD = {place(64, 24, 16, 16), place(80, 24, 16, 16), place(96, 24, 16, 16)};
	static final long[] FOAM = {small(0, 5), small(1, 5), small(2, 5)};
	static final long[] LAVA = {small(4, 5), small(5, 5), small(6, 5), small(7, 5)};
	static final long STREAK = place(64, 0, 1, 16);
	static final long PLAIN = place(73, 1, 2, 2);
	static final long GLOW = place(80, 0, 16, 16);

	private Sprite() {}

	private static long small(int column, int row) {
		return place(8 * column, 8 * row, 8, 8);
	}

	private static long place(int x, int y, int width, int height) {
		return pack((float) x / SHEET, (float) y / SHEET, (float) (x + width) / SHEET, (float) (y + height) / SHEET);
	}

	/** Edges between 0 and 1. */
	static long pack(float left, float top, float right, float bottom) {
		return part(left) | part(top) << 16 | part(right) << 32 | part(bottom) << 48;
	}

	private static long part(float edge) {
		return Math.round(edge * 65535.0) & 0xFFFF;
	}

	static long any(long[] sprites) {
		return sprites[Chance.below(sprites.length)];
	}
}
