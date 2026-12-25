package de.raindancer118.damascium.engine;

import java.util.Arrays;

/** Collects rectangles along the grid for {@link FarTerrain#pack}. Each one is an entry as {@link FarQuads} writes them. */
public final class FarFaces {
	public static final int DOWN = 0;
	public static final int UP = 1;
	public static final int NORTH = 2;
	public static final int SOUTH = 3;
	public static final int WEST = 4;
	public static final int EAST = 5;

	private static final int AT_FIRST = 1024;

	private int[] entries = new int[AT_FIRST * FarQuads.WORDS];
	private int count;

	/**
	 * Adds a face whose lowest corner is at x, y and z.
	 *
	 * @param along its size along x, or along z if it looks west or east
	 * @param across its size along y, or along z if it looks down or up
	 * @param light as in the shaders of Minecraft, blocks in the lower four bits and the sky in the others
	 * @param material one of the numbers that packs know from Distant Horizons
	 * @param color red in the lowest byte
	 * @param texture its number in {@link FarTextures}, or 0 for none
	 * @param edges what stands around it, one bit each. See farDarkness in edges.glsl
	 */
	public void add(int side, int x, int y, int z, int along, int across, int light, int material, int color, int texture, int edges) {
		int at = count++ * FarQuads.WORDS;
		if (at == entries.length) {
			entries = Arrays.copyOf(entries, 2 * at);
		}
		// Distant Horizons has it the other way round
		int turned = light << 4 & 0xF0 | light >> 4 & 0xF;
		entries[at] = x | y << 16;
		entries[at + 1] = z | along << 16;
		entries[at + 2] = across | turned << 16 | material << 24 | side << 29;
		entries[at + 3] = color;
		entries[at + 4] = texture | edges << 16;
	}

	public int count() {
		return count;
	}

	/** @return {@link FarQuads#WORDS} for each face, and then anything. Only good until the next one is added */
	int[] entries() {
		return entries;
	}

	public void clear() {
		count = 0;
	}
}
