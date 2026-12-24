package de.raindancer118.damascium.ground;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

/**
 * Answers for the biomes of the blocks in a single chunk, which the rules for the surface ask for again and again. If all cells around a
 * block have the same biome, Minecraft's expensive search for the nearest one is left out. Theorem 11 of docs/proof/ground.md.
 */
final class ChunkBiomes extends BiomeManager {
	/** Cells of 4 x 4 x 4 blocks, shifted by two, so a chunk touches five of them. Each lies between the biomes at its corners. */
	private static final int CELLS = 5;
	private static final int CORNERS = CELLS + 1;
	/** Instead of a biome, if there are several at the corners of a cell. */
	private static final Object SEVERAL = new Object();

	private final NoiseBiomeSource source;
	private final int minX;
	private final int minY;
	private final int minZ;
	/** Both by height, then x, then z. Null if nobody has asked yet. */
	private final Holder<Biome>[] corners;
	private final Object[] cells;

	@SuppressWarnings("unchecked")
	ChunkBiomes(NoiseBiomeSource source, long seed, ChunkPos chunk, LevelHeightAccessor heights) {
		super(source, seed);
		this.source = source;
		minX = cellCoord(chunk.getMinBlockX());
		minY = cellCoord(heights.getMinBuildHeight());
		minZ = cellCoord(chunk.getMinBlockZ());
		// Up to one block above the highest one, as that is where a surface may be
		int layers = cellCoord(heights.getMaxBuildHeight()) - minY + 1;
		corners = new Holder[CORNERS * CORNERS * (layers + 1)];
		cells = new Object[CELLS * CELLS * layers];
	}

	private static int cellCoord(int block) {
		return block - 2 >> 2;
	}

	@Override
	@SuppressWarnings("unchecked")
	public Holder<Biome> getBiome(BlockPos pos) {
		int x = cellCoord(pos.getX()) - minX;
		int y = cellCoord(pos.getY()) - minY;
		int z = cellCoord(pos.getZ()) - minZ;
		int index = (y * CELLS + x) * CELLS + z;
		if (x < 0 || x >= CELLS || z < 0 || z >= CELLS || y < 0 || index >= cells.length) {
			return super.getBiome(pos);
		}
		var biome = cells[index];
		if (biome == null) {
			biome = findSingle(x, y, z);
			cells[index] = biome;
		}
		return biome == SEVERAL ? super.getBiome(pos) : (Holder<Biome>) biome;
	}

	/** @return the biome at all corners of the cell, or {@link #SEVERAL} */
	private Object findSingle(int x, int y, int z) {
		var first = corner(x, y, z);
		for (int i = 1; i < 8; i++) {
			if (corner(x + (i >> 2), y + (i >> 1 & 1), z + (i & 1)) != first) {
				return SEVERAL;
			}
		}
		return first;
	}

	private Holder<Biome> corner(int x, int y, int z) {
		int index = (y * CORNERS + x) * CORNERS + z;
		var biome = corners[index];
		if (biome == null) {
			biome = source.getNoiseBiome(minX + x, minY + y, minZ + z);
			corners[index] = biome;
		}
		return biome;
	}
}
