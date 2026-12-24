package de.raindancer118.damascium.memory;

import net.minecraft.util.ZeroBitStorage;

/**
 * Three of four sections consist of one block and one biome only. What they store is nothing but a size, and nothing in it ever changes.
 */
public final class EmptyStorage {
	private static final ZeroBitStorage SECTION = new ZeroBitStorage(4096);
	private static final ZeroBitStorage BIOMES = new ZeroBitStorage(64);

	private EmptyStorage() {}

	public static ZeroBitStorage of(int size) {
		return size == SECTION.getSize() ? SECTION : size == BIOMES.getSize() ? BIOMES : new ZeroBitStorage(size);
	}
}
