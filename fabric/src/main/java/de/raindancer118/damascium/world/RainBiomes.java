package de.raindancer118.damascium.world;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;

/**
 * The biomes of the 441 columns around the eye in which it may rain or snow. Minecraft searches for each of them in every frame.
 * See docs/proof/world.md, lemma "rain".
 */
public final class RainBiomes {
	/** At least the 21 columns from side to side, or those of one frame would push each other out. */
	private static final int SIDE = 32;
	/** A biome is the one of a place up to two blocks away. */
	private static final int BLUR = 2;

	@SuppressWarnings("unchecked")
	private final Holder<Biome>[] biomes = new Holder[SIDE * SIDE];
	private final long[] names = new long[SIDE * SIDE];
	private int height;

	private static int place(int x, int z) {
		return x & SIDE - 1 | (z & SIDE - 1) * SIDE;
	}

	/** @return null if nobody has looked for it yet */
	public Holder<Biome> get(BlockPos pos) {
		int place = place(pos.getX(), pos.getZ());
		return pos.getY() == height && names[place] == ChunkPos.asLong(pos.getX(), pos.getZ()) ? biomes[place] : null;
	}

	public void put(BlockPos pos, Holder<Biome> biome) {
		if (pos.getY() != height) {
			forget();
			height = pos.getY();
		}
		int place = place(pos.getX(), pos.getZ());
		names[place] = ChunkPos.asLong(pos.getX(), pos.getZ());
		biomes[place] = biome;
	}

	void forget() {
		Arrays.fill(biomes, null);
	}

	void forget(int chunkX, int chunkZ) {
		int fromX = (chunkX << 4) - BLUR, fromZ = (chunkZ << 4) - BLUR;
		for (int z = fromZ; z < fromZ + 16 + 2 * BLUR; z++) {
			for (int x = fromX; x < fromX + 16 + 2 * BLUR; x++) {
				int place = place(x, z);
				if (names[place] == ChunkPos.asLong(x, z)) {
					biomes[place] = null;
				}
			}
		}
	}
}
