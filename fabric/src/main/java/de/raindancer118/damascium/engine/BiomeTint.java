package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.PlainTint;
import de.raindancer118.damascium.Settings;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;

/**
 * Colours of grass, leaves and water in one section, blended between biomes like Minecraft does it. Works on whole layers: neighbouring
 * blocks share nearly all biomes they blend, and most sections only have a single one anyway.
 */
final class BiomeTint {
	private static final int RESOLVERS = 4;
	static final int MOST_RADIUS = 7;
	private static final int WIDEST = 16 + 2 * MOST_RADIUS;

	private final ColorResolver[] resolvers = new ColorResolver[RESOLVERS];
	private final int[][] colors = new int[RESOLVERS][16 * 16 * 16];
	private final int[] done = new int[RESOLVERS];
	/**
	 * The biome of every block of the last layer, and what colours came of them. The height only matters for the biome, so layers with the
	 * same ones look the same.
	 */
	private final Biome[] biomes = new Biome[WIDEST * WIDEST];
	private final Biome[][] colored = new Biome[RESOLVERS][WIDEST * WIDEST];
	private final int[][] raw = new int[RESOLVERS][WIDEST * WIDEST];
	private final int[] lastLayer = new int[RESOLVERS];
	private int biomeLayer;
	private final long[] sums = new long[WIDEST * 16];
	private ClientLevel level;
	private SectionBiomes around;
	/** The first block of the section, and how many blocks around each one are blended. */
	private int startX;
	private int startY;
	private int startZ;
	private int radius;
	/** The biome of all blocks around, null if there are several. */
	private Biome only;
	private boolean isPlain;

	/** @param around the biomes for the same section and at least the same radius, which are read on first use */
	void open(ClientLevel level, SectionBiomes around, int startX, int startY, int startZ, int radius) {
		this.level = level;
		this.around = around;
		this.startX = startX;
		this.startY = startY;
		this.startZ = startZ;
		this.radius = Math.min(radius, MOST_RADIUS);
		isPlain = !Settings.get().biomeColors;
		biomeLayer = -1;
		Arrays.fill(lastLayer, -1);
		Arrays.fill(resolvers, null);
		Arrays.fill(done, 0);
	}

	int at(BlockPos pos, ColorResolver resolver) {
		int plain = isPlain ? PlainTint.of(resolver) : -1;
		if (plain != -1) {
			return plain;
		}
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
		int width = 16 + 2 * radius;
		if (biomeLayer < 0) {
			only = around.only();
			Arrays.fill(biomes, 0, width * width, only);
		}
		if (only == null && biomeLayer != y) {
			around.read(y, biomeLayer, radius, biomes);
		}
		biomeLayer = y;
		int last = lastLayer[index];
		lastLayer[index] = y;
		int[] to = colors[index];
		int first = y << 8;
		boolean isFirst = last < 0;
		boolean isChanged = (isFirst || only == null) && colorBiomes(resolver, index, width, isFirst);
		if (!isChanged) {
			System.arraycopy(to, last << 8, to, first, 256);
			return;
		}
		int[] raw = this.raw[index];
		if (radius == 0 || isEven(raw, width * width)) {
			for (int i = 0; i < 256; i++) {
				// Blending drops the highest byte, a radius of 0 keeps it
				to[first + i] = radius == 0 ? raw[i] : raw[0] & 0xFFFFFF;
			}
			return;
		}
		blend(raw, radius, to, first, sums);
	}

	/**
	 * Asks for the colours of all blocks around, or only where the biome is another one than in the layer before.
	 *
	 * @return whether there was anything to ask for
	 */
	private boolean colorBiomes(ColorResolver resolver, int index, int width, boolean isFirst) {
		int[] raw = this.raw[index];
		var colored = this.colored[index];
		boolean isChanged = false;
		for (int i = 0; i < width * width; i++) {
			var biome = biomes[i];
			if (isFirst || biome != colored[i]) {
				colored[i] = biome;
				raw[i] = resolver.getColor(biome, startX - radius + i % width, startZ - radius + i / width);
				isChanged = true;
			}
		}
		return isChanged;
	}

	private static boolean isEven(int[] colors, int count) {
		for (int i = 1; i < count; i++) {
			if ((colors[i] ^ colors[0]) << 8 != 0) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Average of the square around each block: first along x, then along z.
	 * @param sums is used up, one row of 16 per row of colours
	 */
	static void blend(int[] raw, int radius, int[] to, int first, long[] sums) {
		int side = 2 * radius + 1;
		int width = 16 + 2 * radius;
		for (int z = 0; z < width; z++) {
			int row = z * width;
			long sum = 0;
			for (int x = 0; x < side - 1; x++) {
				sum += apart(raw[row + x]);
			}
			for (int x = 0; x < 16; x++) {
				sum += apart(raw[row + x + side - 1]);
				sums[z << 4 | x] = sum;
				sum -= apart(raw[row + x]);
			}
		}
		long part = part(side * side);
		for (int x = 0; x < 16; x++) {
			long sum = 0;
			for (int z = 0; z < side - 1; z++) {
				sum += sums[z << 4 | x];
			}
			for (int z = 0; z < 16; z++) {
				sum += sums[z + side - 1 << 4 | x];
				int red = (int) ((sum >>> 42) * part >>> 24);
				int green = (int) ((sum >>> 21 & 0x1FFFFF) * part >>> 24);
				int blue = (int) ((sum & 0x1FFFFF) * part >>> 24);
				to[first | z << 4 | x] = red << 16 | green << 8 | blue;
				sum -= sums[z << 4 | x];
			}
		}
	}

	/** @return what to multiply with instead of dividing by the count, times 2^24. Exact for all sums of up to 15 * 15 colours */
	static long part(int count) {
		return ((1 << 24) + count - 1) / count;
	}

	/** The three colours with 21 bits each, so they add up side by side. */
	private static long apart(int color) {
		return (long) (color & 0xFF0000) << 26 | (long) (color & 0xFF00) << 13 | color & 0xFF;
	}
}
