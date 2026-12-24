package de.raindancer118.damascium.memory;

import net.minecraft.util.ZeroBitStorage;

/**
 * Storages for sections that consist of one block or one biome only, which is three of four. Such a storage is nothing but a size, and it
 * never changes, so all sections share the same two. Theorem 8 of docs/proof/start.md.
 */
public final class EmptyStorage {
	/** For the blocks of a section, and for its biomes, which are cubes of 4 x 4 x 4 blocks. */
	private static final ZeroBitStorage BLOCKS = new ZeroBitStorage(16 * 16 * 16);
	private static final ZeroBitStorage BIOMES = new ZeroBitStorage(4 * 4 * 4);

	private EmptyStorage() {}

	public static ZeroBitStorage of(int size) {
		if (size == BLOCKS.getSize()) {
			return BLOCKS;
		}
		return size == BIOMES.getSize() ? BIOMES : new ZeroBitStorage(size);
	}
}
