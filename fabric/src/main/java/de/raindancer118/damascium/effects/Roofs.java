package de.raindancer118.damascium.effects;

import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Where the rain ends in each column around the player, and whether there is any. A chunk knows that too, but asking for thousands of drops
 * in every tick takes much longer than asking here.
 */
final class Roofs {
	/** Finds out about a column. */
	interface Look {
		int height(int x, int z);

		/** From 0 to 15, of blocks. */
		int light(int x, int height, int z);

		boolean rains(int x, int height, int z);
	}

	/** Has to be a power of two, and more than twice as far as anybody looks. */
	private static final int WIDTH = 64;
	/** In ticks, then somebody may have built something. Not all of them at once. */
	private static final int LASTS = 32;

	private final Look look;
	private final long[] column = new long[WIDTH * WIDTH];
	private final int[] until = new int[WIDTH * WIDTH];
	private final int[] height = new int[WIDTH * WIDTH];
	private final byte[] light = new byte[WIDTH * WIDTH];
	private final boolean[] rains = new boolean[WIDTH * WIDTH];
	private int now;

	Roofs(Look look) {
		this.look = look;
		Arrays.fill(until, Integer.MIN_VALUE);
	}

	void tick() {
		now++;
	}

	private int find(int x, int z) {
		int index = (x & WIDTH - 1) + WIDTH * (z & WIDTH - 1);
		long key = (long) x << 32 | z & 0xFFFFFFFFL;
		if (until[index] <= now || column[index] != key) {
			column[index] = key;
			until[index] = now + LASTS + (x * 7 + z * 13 & 15);
			height[index] = look.height(x, z);
			light[index] = (byte) look.light(x, height[index], z);
			rains[index] = look.rains(x, height[index], z);
		}
		return index;
	}

	/** @return the lowest free block below the sky */
	int height(int x, int z) {
		return height[find(x, z)];
	}

	boolean rains(int x, int z) {
		return rains[find(x, z)];
	}

	/** The light just above, as in {@link Swarm#light}. */
	int light(int x, int z) {
		return light[find(x, z)] | 15 << 8;
	}

	static Look of(ClientLevel level) {
		var pos = new BlockPos.MutableBlockPos();
		return new Look() {
			@Override
			public int height(int x, int z) {
				return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			}

			@Override
			public int light(int x, int height, int z) {
				return level.getBrightness(LightLayer.BLOCK, pos.set(x, height, z));
			}

			@Override
			public boolean rains(int x, int height, int z) {
				return level.getBiome(pos.set(x, height, z)).value().getPrecipitationAt(pos) == Biome.Precipitation.RAIN;
			}
		};
	}
}
