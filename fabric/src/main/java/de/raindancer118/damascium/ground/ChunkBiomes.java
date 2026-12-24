package de.raindancer118.damascium.ground;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

/** The biomes of a single chunk, for whoever asks for many of them. See docs/proof/ground.md, theorem 11. */
final class ChunkBiomes extends BiomeManager {
	private static final int CORNERS = 6;
	private static final int CELLS = CORNERS - 1;
	private static final Object SEVERAL = new Object();

	private final NoiseBiomeSource source;
	private final int minX;
	private final int minY;
	private final int minZ;
	private final Holder<Biome>[] corners;
	/** The only biome in question, {@link #SEVERAL}, or null if nobody has asked yet */
	private final Object[] cells;

	@SuppressWarnings("unchecked")
	ChunkBiomes(NoiseBiomeSource source, long seed, ChunkPos chunk, LevelHeightAccessor heights) {
		super(source, seed);
		this.source = source;
		minX = before(chunk.getMinBlockX());
		minY = before(heights.getMinBuildHeight());
		minZ = before(chunk.getMinBlockZ());
		// One block above the highest one, as that is where a surface may be
		int layers = before(heights.getMaxBuildHeight()) - minY + 1;
		corners = new Holder[CORNERS * CORNERS * (layers + 1)];
		cells = new Object[CELLS * CELLS * layers];
	}

	private static int before(int block) {
		return block - 2 >> 2;
	}

	@Override
	public Holder<Biome> getBiome(BlockPos pos) {
		int x = before(pos.getX()) - minX;
		int y = before(pos.getY()) - minY;
		int z = before(pos.getZ()) - minZ;
		int cell = (y * CELLS + x) * CELLS + z;
		if (x < 0 || x >= CELLS || z < 0 || z >= CELLS || y < 0 || cell >= cells.length) {
			return super.getBiome(pos);
		}
		var biome = cells[cell];
		if (biome == null) {
			cells[cell] = biome = only(x, y, z);
		}
		@SuppressWarnings("unchecked")
		var only = biome == SEVERAL ? super.getBiome(pos) : (Holder<Biome>) biome;
		return only;
	}

	private Object only(int x, int y, int z) {
		var first = corner(x, y, z);
		for (int i = 1; i < 8; i++) {
			if (corner(x + (i >> 2), y + (i >> 1 & 1), z + (i & 1)) != first) {
				return SEVERAL;
			}
		}
		return first;
	}

	private Holder<Biome> corner(int x, int y, int z) {
		int corner = (y * CORNERS + x) * CORNERS + z;
		var biome = corners[corner];
		if (biome == null) {
			corners[corner] = biome = source.getNoiseBiome(minX + x, minY + y, minZ + z);
		}
		return biome;
	}
}
