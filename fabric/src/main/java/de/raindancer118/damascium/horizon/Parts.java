package de.raindancer118.damascium.horizon;

/**
 * The sixteen parts of a tile, four along x and z, with one bit for each. A part is as large as a tile that is two levels finer. See
 * farIsFiner in far.glsl.
 */
final class Parts {
	static final int ALONG = 4;
	static final int ALL = 0xFFFF;
	/** Those that the first child of a tile fills. */
	private static final int FIRST_CHILD = 0x33;

	private Parts() {}

	/**
	 * @param child which one of the four, as in {@link TileKey#child}
	 * @param some parts of it
	 * @return those of its parent that lie in there
	 */
	static int ofParent(int child, int some) {
		int found = 0;
		for (int i = 0; i < 4; i++) {
			int needed = FIRST_CHILD << 2 * (i & 1) + 2 * ALONG * (i >> 1);
			if ((some & needed) == needed) {
				found |= 1 << 2 * (child & 1) + (i & 1) + ALONG * (2 * (child >> 1) + (i >> 1));
			}
		}
		return found;
	}

	/** @return the number of the part that a finer tile lies in, or of the first one that it fills */
	static int of(long tile, long finer) {
		int levels = TileKey.level(tile) - TileKey.level(finer);
		int x = TileKey.x(finer) - (TileKey.x(tile) << levels);
		int z = TileKey.z(finer) - (TileKey.z(tile) << levels);
		return (z * ALONG >> levels) * ALONG + (x * ALONG >> levels);
	}
}
