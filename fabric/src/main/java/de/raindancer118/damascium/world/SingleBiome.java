package de.raindancer118.damascium.world;

import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;

/**
 * Answers which biome a block has if there is only one around it. Minecraft mixes the borders of biomes with ten large multiplications for
 * each of eight cells, although nearly all blocks are far away from any border. Theorem 16 of docs/proof/world.md.
 */
public final class SingleBiome {
	/** Implemented by {@code ServerChunkCache}. */
	public interface Loaded {
		/** @return null if the chunk is not completely there, or on any thread but the one of the server */
		ChunkAccess damascium$getLoaded(int x, int z);
	}

	private SingleBiome() {}

	/**
	 * Makes a container small that has only one biome. Minecraft fills containers that have the default biome in their palette already, so
	 * in new land that one stays there forever.
	 *
	 * @return the same biomes, in a container with a single value if there are no others
	 */
	public static PalettedContainerRO<Holder<Biome>> simplify(PalettedContainerRO<Holder<Biome>> biomes) {
		if (!(biomes instanceof PalettedContainer<Holder<Biome>> container) || container.data.storage().getBits() == 0) {
			return biomes;
		}
		var storage = container.data.storage();
		int first = storage.get(0);
		for (int i = 1; i < storage.getSize(); i++) {
			if (storage.get(i) != first) {
				return biomes;
			}
		}
		return new PalettedContainer<>(container.registry, container.data.palette().valueFor(first), container.strategy);
	}

	/** @return the biome of this block, or null if there may be several around it or if a chunk is missing */
	public static Holder<Biome> find(Loaded chunks, int blockX, int blockY, int blockZ) {
		// The biome is the one of a cell of 4 x 4 x 4 blocks: this one or the next one in each direction
		int cellX = blockX - 2 >> 2;
		int cellY = blockY - 2 >> 2;
		int cellZ = blockZ - 2 >> 2;
		Holder<Biome> only = null;
		for (int chunkX = cellX >> 2; chunkX <= cellX + 1 >> 2; chunkX++) {
			for (int chunkZ = cellZ >> 2; chunkZ <= cellZ + 1 >> 2; chunkZ++) {
				var chunk = chunks.damascium$getLoaded(chunkX, chunkZ);
				var biome = chunk == null ? null : singleBiome(chunk, cellY);
				if (biome == null || only != null && only != biome) {
					return null;
				}
				only = biome;
			}
		}
		return only;
	}

	/** @return the only biome in the sections with the cells {@code cellY} and {@code cellY + 1}, or null if there may be more */
	private static Holder<Biome> singleBiome(ChunkAccess chunk, int cellY) {
		var sections = chunk.getSections();
		int zeroIndex = chunk.getSectionIndex(0);
		int first = Mth.clamp((cellY >> 2) + zeroIndex, 0, sections.length - 1);
		int last = Mth.clamp((cellY + 1 >> 2) + zeroIndex, 0, sections.length - 1);
		var biome = singleBiome(sections[first]);
		return first == last || singleBiome(sections[last]) == biome ? biome : null;
	}

	private static Holder<Biome> singleBiome(LevelChunkSection section) {
		return section.getBiomes() instanceof PalettedContainer<Holder<Biome>> biomes ? SectionPacking.singleValue(biomes) : null;
	}
}
