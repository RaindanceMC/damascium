package de.raindancer118.damascium.horizon;

import java.util.Arrays;

/** The colors of grass, leaves and water in every column of a tile, blended between biomes like nearby. Not for several threads at once. */
final class TileTint {
	interface Source {
		/** @return the color that a biome has at this block, with red above green above blue */
		int color(int kind, int biome, double x, double z);
	}

	static final int KINDS = 4;

	private final Source source;
	private final int[][] colors = new int[KINDS][];
	private final boolean[] isKnown = new boolean[KINDS];
	private int[] biomes = {};
	private long[] sums = {};
	/** For each column the sum of the rows that the square at hand covers. */
	private long[] ofColumns = {};
	private long tile;
	private int side;
	/** How many columns around each one are blended, and how many there are with those. */
	private int radius;
	private int width;

	TileTint(Source source) {
		this.source = source;
	}

	/**
	 * @param tile where it is, see {@link TileKey}
	 * @param neighbours in the north, south, west and east, null for one that nobody knows
	 * @param radius in blocks
	 */
	void open(long tile, Columns columns, Columns[] neighbours, int radius) {
		this.tile = tile;
		side = columns.side;
		this.radius = radius >> TileKey.level(tile);
		width = side + 2 * this.radius;
		Arrays.fill(isKnown, false);
		if (biomes.length != width * width) {
			biomes = new int[width * width];
		}
		for (int z = 0; z < width; z++) {
			for (int x = 0; x < width; x++) {
				biomes[z * width + x] = biome(columns, neighbours, x - this.radius, z - this.radius);
			}
		}
	}

	/** Across the corners nobody is asked, the nearest column inside stands in for those. */
	private int biome(Columns columns, Columns[] neighbours, int x, int z) {
		int insideX = Math.clamp(x, 0, side - 1);
		int insideZ = Math.clamp(z, 0, side - 1);
		if ((x == insideX) != (z == insideZ)) {
			var next = neighbours[z < 0 ? 0 : z >= side ? 1 : x < 0 ? 2 : 3];
			int column = Math.floorMod(z, side) * side + Math.floorMod(x, side);
			if (next != null && next.isKnown(column)) {
				return next.biome(column);
			}
		}
		return columns.biome(insideZ * side + insideX);
	}

	/** @param kind below {@link #KINDS}, the source knows what that is */
	int color(int kind, int column) {
		if (!isKnown[kind]) {
			isKnown[kind] = true;
			find(kind);
		}
		return colors[kind][column];
	}

	private void find(int kind) {
		if (colors[kind] == null || colors[kind].length != side * side) {
			colors[kind] = new int[side * side];
		}
		if (sums.length < width * width) {
			sums = new long[width * width];
			ofColumns = new long[width];
		}
		int cell = 1 << TileKey.level(tile);
		double west = (double) TileKey.x(tile) * TileKey.blocks(TileKey.level(tile));
		double north = (double) TileKey.z(tile) * TileKey.blocks(TileKey.level(tile));
		for (int z = 0; z < width; z++) {
			for (int x = 0; x < width; x++) {
				int biome = biomes[z * width + x];
				// Minecraft asks for whole numbers, some swamps have another color at each
				int color = biome == Columns.UNKNOWN ? 0
						: source.color(kind, biome, west + (x - radius) * cell + cell / 2, north + (z - radius) * cell + cell / 2);
				sums[z * width + x] = biome == Columns.UNKNOWN ? 0 : apart(color);
			}
		}
		blend(colors[kind]);
	}

	/** Averages the numbers and not the light, because Minecraft does. Those that nobody knows do not count. */
	private void blend(int[] to) {
		int more = 2 * radius;
		Arrays.fill(ofColumns, 0, width, 0);
		for (int z = -more; z < side; z++) {
			// From one square to the next, one row or column comes in and one goes out. So a large radius takes no longer than a small one
			for (int x = 0; x < width; x++) {
				ofColumns[x] += sums[(z + more) * width + x] - (z > 0 ? sums[(z - 1) * width + x] : 0);
			}
			long sum = 0;
			for (int x = -more; x < side && z >= 0; x++) {
				sum += ofColumns[x + more] - (x > 0 ? ofColumns[x - 1] : 0);
				if (x >= 0) {
					to[z * side + x] = mean(sum, to[z * side + x]);
				}
			}
		}
	}

	private static int mean(long sum, int otherwise) {
		int count = (int) sum & COUNT;
		if (count == 0) {
			return otherwise;
		}
		int red = (int) (sum >>> RED) / count;
		int green = ((int) (sum >>> GREEN) & SUM) / count;
		int blue = ((int) (sum >>> BLUE) & SUM) / count;
		return red << 16 | green << 8 | blue;
	}

	// Sums of up to 15 * 15 colors fit next to each other, together with how many they are

	private static final int BLUE = 8;
	private static final int GREEN = 24;
	private static final int RED = 40;
	private static final int SUM = 0xFFFF;
	private static final int COUNT = 0xFF;

	private static long apart(int color) {
		return (long) (color >> 16 & 0xFF) << RED | (long) (color >> 8 & 0xFF) << GREEN | (long) (color & 0xFF) << BLUE | 1;
	}
}
