package de.raindancer118.damascium.world;

import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.SingleValuePalette;

/** The biome of a block when there is only one around it. See docs/proof/world.md, theorem 16. */
public final class SingleBiome {
	public interface Loaded {
		/** @return null if it is not completely there, or if somebody asks who is not allowed to */
		ChunkAccess damascium$loaded(int x, int z);
	}

	private SingleBiome() {}

	/**
	 * Minecraft fills containers that have the biome of an empty world in their palette, so in new land that one stays there forever.
	 *
	 * @return the same biomes, in a container for a single one if there are no others
	 */
	public static PalettedContainerRO<Holder<Biome>> simplest(PalettedContainerRO<Holder<Biome>> biomes) {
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

	/** @return the biome of this block, or null if there may be several */
	public static Holder<Biome> find(Loaded chunks, int blockX, int blockY, int blockZ) {
		// It is that of one of the eight corners from here to one further
		int x = blockX - 2 >> 2;
		int y = blockY - 2 >> 2;
		int z = blockZ - 2 >> 2;
		Holder<Biome> only = null;
		for (int chunkX = x >> 2; chunkX <= x + 1 >> 2; chunkX++) {
			for (int chunkZ = z >> 2; chunkZ <= z + 1 >> 2; chunkZ++) {
				var chunk = chunks.damascium$loaded(chunkX, chunkZ);
				if (chunk == null) {
					return null;
				}
				var sections = chunk.getSections();
				int above = chunk.getSectionIndex(0);
				int last = Mth.clamp((y + 1 >> 2) + above, 0, sections.length - 1);
				for (int i = Mth.clamp((y >> 2) + above, 0, sections.length - 1); i <= last; i++) {
					var here = sections[i].getBiomes() instanceof PalettedContainer<Holder<Biome>> biomes
							&& biomes.data.palette() instanceof SingleValuePalette<Holder<Biome>> palette ? palette.value : null;
					if (here == null || only != null && only != here) {
						return null;
					}
					only = here;
				}
			}
		}
		return only;
	}
}
