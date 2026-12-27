package de.raindancer118.damascium.horizon;

import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.PalettedContainerRO;

/** Which biome each block of a chunk is in. Chunks store them block by block. */
final class ChunkBiomes {
	private static final int IN_SECTION = 15;

	private final PalettedContainerRO<Holder<Biome>>[] sections;
	private final Holder<Biome> usual;

	/**
	 * @param sections null where nothing is known
	 * @param usual what is there then
	 */
	ChunkBiomes(PalettedContainerRO<Holder<Biome>>[] sections, ChunkPos pos, ChunkBlocks.World world, Holder<Biome> usual) {
		this.sections = sections;
		this.usual = usual;
	}

	/** @return what moves the borders between biomes. Nothing does any more */
	static long seed(Level level) {
		return 0;
	}

	static PalettedContainerFactory containers(Registry<Biome> biomes) {
		return PalettedContainerFactory.create(biomes);
	}

	static Codec<PalettedContainerRO<Holder<Biome>>> codec(PalettedContainerFactory containers) {
		return containers.biomeContainerCodec();
	}

	/** @param y from the lowest block of the world */
	Holder<Biome> at(int x, int y, int z) {
		var section = sections[y >> 4];
		return section == null ? usual : section.get(x, y & IN_SECTION, z);
	}
}
