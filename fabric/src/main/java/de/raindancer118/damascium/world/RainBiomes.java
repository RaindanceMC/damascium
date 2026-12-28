package de.raindancer118.damascium.world;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;

/**
 * The biomes of the 441 columns around the eye in which it may rain or snow. Minecraft searches for each of them in every frame, here only
 * for those that are new. Used only by the render thread. Lemma "rain" of docs/proof/world.md.
 */
public final class RainBiomes {
	/** Implemented by {@code ClientLevel}. On 1.21.1 {@link SkyColors} has them. */
	public interface Holding {
		RainBiomes damascium$rainBiomes();
	}

	/** At least the 21 columns from side to side, or those of one frame would push each other out. */
	private static final int SIDE = 32;
	/** The biome of a block is the one of a cell up to two blocks away. */
	private static final int BLUR_BLOCKS = 2;

	/** By column, null if it is unknown. A column always has the same slot, and columns 32 blocks apart share it. */
	@SuppressWarnings("unchecked")
	private final Holder<Biome>[] biomes = new Holder[SIDE * SIDE];
	/** The columns that the biomes belong to. */
	private final long[] keys = new long[SIDE * SIDE];
	/** The height at which all of them were asked for. */
	private int height;

	/** All that is asked for in this frame is at this height. Whoever asks about others gets no answer and leaves none. */
	public void lookAt(int height) {
		if (height != this.height) {
			clear();
			this.height = height;
		}
	}

	private static int slot(int x, int z) {
		return x & SIDE - 1 | (z & SIDE - 1) * SIDE;
	}

	/** @return null if the biome is not known */
	public Holder<Biome> get(BlockPos pos) {
		int slot = slot(pos.getX(), pos.getZ());
		return pos.getY() == height && keys[slot] == ChunkPos.asLong(pos.getX(), pos.getZ()) ? biomes[slot] : null;
	}

	public void put(BlockPos pos, Holder<Biome> biome) {
		if (pos.getY() != height) {
			return;
		}
		int slot = slot(pos.getX(), pos.getZ());
		keys[slot] = ChunkPos.asLong(pos.getX(), pos.getZ());
		biomes[slot] = biome;
	}

	public void clear() {
		Arrays.fill(biomes, null);
	}

	public void invalidateChunk(int chunkX, int chunkZ) {
		int fromX = (chunkX << 4) - BLUR_BLOCKS;
		int fromZ = (chunkZ << 4) - BLUR_BLOCKS;
		for (int z = fromZ; z < fromZ + 16 + 2 * BLUR_BLOCKS; z++) {
			for (int x = fromX; x < fromX + 16 + 2 * BLUR_BLOCKS; x++) {
				int slot = slot(x, z);
				if (keys[slot] == ChunkPos.asLong(x, z)) {
					biomes[slot] = null;
				}
			}
		}
	}
}
