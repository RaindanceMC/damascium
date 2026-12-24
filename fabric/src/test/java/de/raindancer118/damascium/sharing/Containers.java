package de.raindancer118.damascium.sharing;

import com.mojang.serialization.Codec;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.IdMap;
import net.minecraft.core.Registry;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

/** How containers are made, which differs from version to version. */
final class Containers {
	private Containers() {}

	static PalettedContainer<BlockState> of(BlockState state) {
		return of(Block.BLOCK_STATE_REGISTRY, state);
	}

	static PalettedContainer<BlockState> of(IdMap<BlockState> ids, BlockState state) {
		return new PalettedContainer<>(ids, state, PalettedContainer.Strategy.SECTION_STATES);
	}

	/** With as few places as there are for biomes. */
	static PalettedContainer<BlockState> small(BlockState state) {
		return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, state, PalettedContainer.Strategy.SECTION_BIOMES);
	}

	static Codec<PalettedContainer<BlockState>> saved() {
		return PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES,
				Blocks.AIR.defaultBlockState());
	}

	static Supplier<LevelChunkSection> sections(Registry<Biome> biomes) {
		return () -> new LevelChunkSection(biomes);
	}

	static Holder<Biome> biome(Registry<Biome> biomes, int id) {
		return biomes.getHolder(id).orElseThrow();
	}

	static HolderLookup.Provider registries() {
		return VanillaRegistries.createLookup();
	}
}
