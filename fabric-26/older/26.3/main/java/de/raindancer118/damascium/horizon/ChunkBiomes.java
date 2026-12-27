package de.raindancer118.damascium.horizon;

import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.PalettedContainerRO;

/** Which biome each block of a chunk is in. Chunks store them for cells of 4x4x4 blocks, and Minecraft moves the borders a bit. */
final class ChunkBiomes {
	private static final int CELL_BITS = 2;
	private static final int HALF_CELL = 2;

	private final PalettedContainerRO<Holder<Biome>>[] sections;
	private final Holder<Biome> usual;
	private final ChunkPos pos;
	private final int bottom;
	private final BiomeManager places;

	/**
	 * @param sections null where nothing is known
	 * @param usual what is there then
	 */
	ChunkBiomes(PalettedContainerRO<Holder<Biome>>[] sections, ChunkPos pos, ChunkBlocks.World world, Holder<Biome> usual) {
		this.sections = sections;
		this.usual = usual;
		this.pos = pos;
		bottom = world.bottom();
		places = new BiomeManager(this::cell, world.zoomSeed());
	}

	static long seed(Level level) {
		return level.getBiomeManager().biomeZoomSeed;
	}

	static PalettedContainerFactory containers(Registry<Biome> biomes) {
		return PalettedContainerFactory.create(new RegistryAccess.ImmutableRegistryAccess(List.of(biomes)));
	}

	static Codec<PalettedContainerRO<Holder<Biome>>> codec(PalettedContainerFactory containers) {
		return containers.biomeContainerCodec();
	}

	/**
	 * The biome of a block is that of one of the eight cells around it. Which one only matters if they differ.
	 *
	 * @param y from the lowest block of the world
	 */
	Holder<Biome> at(int x, int y, int z) {
		var place = pos.getBlockAt(x, (bottom << 4) + y, z);
		int cellX = place.getX() - HALF_CELL >> CELL_BITS;
		int cellY = place.getY() - HALF_CELL >> CELL_BITS;
		int cellZ = place.getZ() - HALF_CELL >> CELL_BITS;
		var first = cell(cellX, cellY, cellZ);
		for (int i = 1; i < 8; i++) {
			if (cell(cellX + (i & 1), cellY + (i >> 1 & 1), cellZ + (i >> 2)) != first) {
				return places.getBiome(place);
			}
		}
		return first;
	}

	/** The chunks around it may not be there, so its own biomes go on across the border. */
	private Holder<Biome> cell(int x, int y, int z) {
		int fromX = pos.getMinBlockX() >> 2;
		int fromZ = pos.getMinBlockZ() >> 2;
		int fromY = bottom << 2;
		int height = Math.clamp(y, fromY, fromY + 4 * sections.length - 1) - fromY;
		var section = sections[height >> 2];
		return section == null ? usual : section.get(Math.clamp(x - fromX, 0, 3), height & 3, Math.clamp(z - fromZ, 0, 3));
	}
}
