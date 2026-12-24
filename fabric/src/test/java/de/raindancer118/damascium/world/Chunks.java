package de.raindancer118.damascium.world;

import java.util.List;
import java.util.Random;
import java.util.stream.StreamSupport;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMap;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Random chunks without a world around them. */
final class Chunks {
	static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-32, 96);
	static final List<BlockState> ALL;
	/** States whose shapes matter: nothing full, nothing empty. */
	static final List<BlockState> SHAPED;

	static {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		ALL = StreamSupport.stream(Block.BLOCK_STATE_REGISTRY.spliterator(), false).toList();
		SHAPED = ALL.stream().filter(state -> state.getBlock().hasDynamicShape() || state.canOcclude() && state.useShapeForLightOcclusion())
				.toList();
	}

	private Chunks() {}

	/** @param air how much of it stays empty, from 0 to 1 */
	static ProtoChunk random(Random random, int x, int z, double air) {
		var sections = new LevelChunkSection[HEIGHT.getSectionsCount()];
		for (int i = 0; i < sections.length; i++) {
			var states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(),
					PalettedContainer.Strategy.SECTION_STATES);
			int kind = random.nextInt(8);
			if (kind == 0) {
				var only = pick(random);
				states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, only, PalettedContainer.Strategy.SECTION_STATES);
			} else if (kind > 1) {
				var few = new BlockState[1 + random.nextInt(kind == 2 ? 600 : 20)];
				for (int k = 0; k < few.length; k++) {
					few[k] = pick(random);
				}
				for (int block = 0; block < 4096; block++) {
					if (random.nextDouble() >= air) {
						states.getAndSetUnchecked(block & 15, block >> 8, block >> 4 & 15, few[random.nextInt(few.length)]);
					}
				}
			}
			sections[i] = new LevelChunkSection(states, null);
		}
		return chunk(sections, x, z);
	}

	static ProtoChunk full(BlockState state, int x, int z) {
		var sections = new LevelChunkSection[HEIGHT.getSectionsCount()];
		for (int i = 0; i < sections.length; i++) {
			sections[i] = new LevelChunkSection(
					new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, state, PalettedContainer.Strategy.SECTION_STATES), null);
		}
		return chunk(sections, x, z);
	}

	/** Without blocks, but with a biome in each cell. */
	static ProtoChunk biomes(IdMap<Holder<Biome>> ids, BiomeManager.NoiseBiomeSource source, int x, int z) {
		var sections = new LevelChunkSection[HEIGHT.getSectionsCount()];
		for (int i = 0; i < sections.length; i++) {
			int bottom = HEIGHT.getMinSection() + i << 2;
			var biomes = new PalettedContainer<>(ids, source.getNoiseBiome(x << 2, bottom, z << 2),
					PalettedContainer.Strategy.SECTION_BIOMES);
			for (int cell = 0; cell < 64; cell++) {
				biomes.getAndSetUnchecked(cell & 3, cell >> 4, cell >> 2 & 3,
						source.getNoiseBiome((x << 2) + (cell & 3), bottom + (cell >> 4), (z << 2) + (cell >> 2 & 3)));
			}
			sections[i] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(),
					PalettedContainer.Strategy.SECTION_STATES), biomes);
		}
		var chunk = chunk(sections, x, z);
		chunk.setPersistedStatus(ChunkStatus.BIOMES);
		return chunk;
	}

	static int bottom(ChunkAccess chunk) {
		return chunk.getMinBuildHeight();
	}

	static void put(ChunkAccess chunk, BlockPos pos, Block block) {
		chunk.setBlockState(pos, block.defaultBlockState(), false);
	}

	private static ProtoChunk chunk(LevelChunkSection[] sections, int x, int z) {
		return new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, sections, null, null, HEIGHT, null, null);
	}

	private static BlockState pick(Random random) {
		var from = random.nextInt(3) == 0 ? ALL : SHAPED;
		return from.get(random.nextInt(from.size()));
	}
}
