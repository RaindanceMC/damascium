package de.raindancer118.damascium.engine;

import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;

/**
 * Colours of grass, leaves and water in one section, blended between biomes like Minecraft does it. Works on whole layers:
 * neighbouring blocks share nearly all biomes they blend, and most sections only have a single one anyway.
 */
final class Tint {
	private static final int RESOLVERS = 4;
	private static final int MOST_RADIUS = 7;
	private static final int WIDEST = 16 + 2 * MOST_RADIUS;
	/** Minecraft shifts biome borders by up to half a cell of 4 blocks, so a block may take the biome of the next one. */
	private static final int CELLS = (WIDEST + 3) / 4 + 2;
	private static final int LAYERS = 6;

	private final ColorResolver[] resolvers = new ColorResolver[RESOLVERS];
	private final int[][] colors = new int[RESOLVERS][16 * 16 * 16];
	private final int[] done = new int[RESOLVERS];
	private final Holder<?>[] cells = new Holder<?>[CELLS * CELLS * LAYERS];
	private final Zoom zoom = new Zoom(CELLS, LAYERS);
	/** The biome of every block of the last layer, and what colours came of them. The height only matters for the biome, so
	 * layers with the same ones look the same. */
	private final Biome[] biomes = new Biome[WIDEST * WIDEST];
	private final Biome[][] colored = new Biome[RESOLVERS][WIDEST * WIDEST];
	private final int[][] raw = new int[RESOLVERS][WIDEST * WIDEST];
	private final int[] lastLayer = new int[RESOLVERS];
	private int biomesOf;
	private final int[] sums = new int[3 * WIDEST * 16];
	private ClientLevel level;
	private int startX;
	private int startY;
	private int startZ;
	private int radius;
	private int cellX;
	private int cellY;
	private int cellZ;
	private boolean cellsKnown;
	private Holder<Biome> only;

	void open(ClientLevel level, int startX, int startY, int startZ, int radius) {
		this.level = level;
		this.startX = startX;
		this.startY = startY;
		this.startZ = startZ;
		this.radius = Math.min(radius, MOST_RADIUS);
		cellsKnown = false;
		biomesOf = -1;
		Arrays.fill(lastLayer, -1);
		Arrays.fill(resolvers, null);
		Arrays.fill(done, 0);
	}

	int at(BlockPos pos, ColorResolver resolver) {
		int x = pos.getX() - startX;
		int y = pos.getY() - startY;
		int z = pos.getZ() - startZ;
		if ((x | y | z) < 0 || (x | y | z) > 15) {
			return level.getBlockTint(pos, resolver);
		}
		int index = 0;
		while (resolvers[index] != resolver) {
			if (resolvers[index] == null) {
				resolvers[index] = resolver;
				break;
			}
			if (++index == RESOLVERS) {
				return level.getBlockTint(pos, resolver);
			}
		}
		if ((done[index] >> y & 1) == 0) {
			done[index] |= 1 << y;
			layer(resolver, index, y);
		}
		return colors[index][y << 8 | z << 4 | x];
	}

	private void layer(ColorResolver resolver, int index, int y) {
		if (!cellsKnown) {
			cellsKnown = true;
			readCells();
		}
		int width = 16 + 2 * radius;
		if (biomesOf < 0 || only == null && biomesOf != y) {
			readBiomes(y, width);
		}
		int[] raw = this.raw[index];
		var colored = this.colored[index];
		int last = lastLayer[index];
		boolean changed = last < 0;
		if (changed || only == null) {
			for (int i = 0; i < width * width; i++) {
				var biome = biomes[i];
				if (last < 0 || biome != colored[i]) {
					colored[i] = biome;
					raw[i] = resolver.getColor(biome, startX - radius + i % width, startZ - radius + i / width);
					changed = true;
				}
			}
		}
		lastLayer[index] = y;
		int[] to = colors[index];
		int first = y << 8;
		if (!changed) {
			System.arraycopy(to, last << 8, to, first, 256);
			return;
		}
		boolean same = true;
		for (int i = 1; same && i < width * width; i++) {
			same = (raw[i] ^ raw[0]) << 8 == 0;
		}
		if (same || radius == 0) {
			for (int i = 0; i < 256; i++) {
				// Blending drops the highest byte, a radius of 0 keeps it
				to[first + i] = radius == 0 ? raw[i] : raw[0] & 0xFFFFFF;
			}
			return;
		}
		blend(raw, to, first, width);
	}

	private void readBiomes(int y, int width) {
		biomesOf = y;
		if (only != null) {
			Arrays.fill(biomes, 0, width * width, only.value());
			return;
		}
		for (int i = 0; i < width * width; i++) {
			biomes[i] = biome(startX - radius + i % width, startY + y, startZ - radius + i / width);
		}
	}

	/** Average of the square around each block: first along x, then along z. */
	private void blend(int[] raw, int[] to, int first, int width) {
		int side = 2 * radius + 1;
		for (int z = 0; z < width; z++) {
			int red = 0;
			int green = 0;
			int blue = 0;
			for (int x = 0; x < width; x++) {
				int color = raw[z * width + x];
				red += color >> 16 & 255;
				green += color >> 8 & 255;
				blue += color & 255;
				if (x >= side) {
					int gone = raw[z * width + x - side];
					red -= gone >> 16 & 255;
					green -= gone >> 8 & 255;
					blue -= gone & 255;
				}
				if (x >= side - 1) {
					int at = 3 * (z * 16 + x - side + 1);
					sums[at] = red;
					sums[at + 1] = green;
					sums[at + 2] = blue;
				}
			}
		}
		int count = side * side;
		for (int x = 0; x < 16; x++) {
			int red = 0;
			int green = 0;
			int blue = 0;
			for (int z = 0; z < width; z++) {
				int at = 3 * (z * 16 + x);
				red += sums[at];
				green += sums[at + 1];
				blue += sums[at + 2];
				if (z >= side) {
					int gone = at - 3 * 16 * side;
					red -= sums[gone];
					green -= sums[gone + 1];
					blue -= sums[gone + 2];
				}
				if (z >= side - 1) {
					to[first | z - side + 1 << 4 | x] = (red / count & 255) << 16 | (green / count & 255) << 8 | blue / count & 255;
				}
			}
		}
	}

	private void readCells() {
		cellX = startX - radius - 2 >> 2;
		cellY = startY - 2 >> 2;
		cellZ = startZ - radius - 2 >> 2;
		zoom.open(level.getBiomeManager().biomeZoomSeed, cellX, cellY, cellZ);
		int width = (startX + 15 + radius - 2 >> 2) + 2 - cellX;
		only = level.getNoiseBiome(cellX, cellY, cellZ);
		for (int y = 0; y < LAYERS; y++) {
			for (int z = 0; z < width; z++) {
				for (int x = 0; x < width; x++) {
					var biome = level.getNoiseBiome(cellX + x, cellY + y, cellZ + z);
					cells[(y * CELLS + z) * CELLS + x] = biome;
					if (biome != only) {
						only = null;
					}
				}
			}
		}
	}

	@SuppressWarnings("unchecked")
	private Biome biome(int x, int y, int z) {
		int at = (((y - 2 >> 2) - cellY) * CELLS + (z - 2 >> 2) - cellZ) * CELLS + (x - 2 >> 2) - cellX;
		var near = cells[at];
		if (near == cells[at + 1] && near == cells[at + CELLS] && near == cells[at + CELLS + 1] && near == cells[at + CELLS * CELLS]
			&& near == cells[at + CELLS * CELLS + 1] && near == cells[at + CELLS * CELLS + CELLS] && near == cells[at + CELLS * CELLS + CELLS + 1]) {
			return ((Holder<Biome>) near).value();
		}
		return ((Holder<Biome>) cells[zoom.cell(x, y, z)]).value();
	}
}
