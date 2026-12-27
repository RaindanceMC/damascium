package de.raindancer118.damascium.sharing;

import com.mojang.serialization.Codec;
import de.raindancer118.damascium.Given;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.IdMap;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** How containers and what consists of them are made, which differs from version to version. */
public final class Containers {
	private Containers() {}

	/** Server and client have a strategy each, although it says the same. */
	static PalettedContainer<BlockState> of(BlockState state) {
		return of(Block.BLOCK_STATE_REGISTRY, state);
	}

	static PalettedContainer<BlockState> of(IdMap<BlockState> ids, BlockState state) {
		return new PalettedContainer<>(state, Strategy.createForBlockStates(ids));
	}

	/** With as few places as there are for biomes. */
	static PalettedContainer<BlockState> small(BlockState state) {
		return new PalettedContainer<>(state, Strategy.createForBiomes(Block.BLOCK_STATE_REGISTRY));
	}

	static Codec<PalettedContainer<BlockState>> saved() {
		return PalettedContainer.codecRW(BlockState.CODEC, Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY),
				Blocks.AIR.defaultBlockState());
	}

	static Supplier<LevelChunkSection> sections(Registry<Biome> biomes) {
		var factory = factory(biomes);
		return () -> new LevelChunkSection(factory);
	}

	public static PalettedContainerFactory factory(Registry<Biome> biomes) {
		return PalettedContainerFactory.create(new RegistryAccess.ImmutableRegistryAccess(List.of(biomes)));
	}

	/** Asks for each place that can have a biome of its own. */
	public static void fill(LevelChunkSection section, Supplier<Holder<Biome>> biomes) {
		section.fillBiomesFromNoise((x, y, z, climate) -> biomes.get(), null, 0, 0, 0);
	}

	public static Holder<Biome> biome(LevelChunk chunk, int x, int y, int z) {
		return chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2);
	}

	/** @return what Minecraft asks for the biomes of a world with nothing but this chunk */
	public static Object biomes(LevelChunk chunk) {
		return new BiomeManager(chunk::getNoiseBiome, 0);
	}

	public static StructureTemplate structure(CompoundTag saved) {
		var structure = new StructureTemplate();
		structure.load(BuiltInRegistries.BLOCK, saved);
		return structure;
	}

	public static PoiManager places(RegionStorageInfo info, Path folder, RegistryAccess registries, ServerLevel level) {
		return new PoiManager(info, folder, DataFixers.getDataFixer(), false, registries, null, level);
	}

	static Holder<Biome> biome(Registry<Biome> biomes, int id) {
		return biomes.get(id).orElseThrow();
	}

	static HolderLookup.Provider registries() {
		return Given.registries();
	}
}
