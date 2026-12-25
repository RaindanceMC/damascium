package de.raindancer118.damascium.engine;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

/** Blocks that somebody else draws for now because they move, so the terrain leaves them out. */
public final class Aside {
	/** Never changed, only replaced. Null if there are none. */
	private static volatile LongSet blocks;

	private Aside() {}

	/** @param positions all of them. The sections they are in have to be built anew then. */
	public static void set(LongSet positions) {
		blocks = positions.isEmpty() ? null : new LongOpenHashSet(positions);
	}

	/** @return null if there are none */
	static LongSet now() {
		return blocks;
	}
}
