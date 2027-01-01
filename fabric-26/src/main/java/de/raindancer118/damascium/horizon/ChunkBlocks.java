package de.raindancer118.damascium.horizon;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

/** A chunk of Minecraft as {@link ChunkScan} wants to see it, loaded or from the disk. */
final class ChunkBlocks implements ChunkScan.Blocks {
	/** What is the same for all chunks of a world. */
	record World(Registry<Biome> biomes, long zoomSeed, boolean hasSky, int bottom, int sections) {
		static World of(Level level) {
			return new World(level.registryAccess().lookupOrThrow(Registries.BIOME), ChunkBiomes.seed(level),
					level.dimensionType().hasSkyLight(), level.getMinSectionY(), level.getSectionsCount());
		}

		/** @param biome may be one of the server, which has others with the same names, even in the same game */
		int number(Holder<Biome> biome) {
			int number = biomes.getId(biome.value());
			return number >= 0 ? number : biome.unwrapKey().map(name -> biomes.getId(biomes.getValue(name))).orElse(number);
		}
	}

	private static final int SECTION_BITS = 4;
	private static final int IN_SECTION = 15;
	private static final int DARK = 0;

	private final World world;
	private final ChunkPos pos;
	/** Of each section the blocks, null if it is empty. */
	private final PalettedContainerRO<BlockState>[] blocks;
	private final PalettedContainerRO<Holder<Biome>>[] biomes;
	/** Null where there is none. */
	private final DataLayer[] skyLight;
	private final DataLayer[] blockLight;
	private final ChunkBiomes places;
	/** The first section above all blocks. */
	private int end;

	@SuppressWarnings("unchecked")
	private ChunkBlocks(World world, ChunkPos pos) {
		this.world = world;
		this.pos = pos;
		blocks = new PalettedContainerRO[world.sections];
		biomes = new PalettedContainerRO[world.sections];
		skyLight = new DataLayer[world.sections];
		blockLight = new DataLayer[world.sections];
		places = new ChunkBiomes(biomes, pos, world, world.biomes.getOrThrow(Biomes.PLAINS));
	}

	/** Has to be called while the chunk and its light are still there. What it holds may be read later. */
	static ChunkBlocks of(LevelChunk chunk, Level level, World world) {
		var found = new ChunkBlocks(world, chunk.getPos());
		var sky = level.getLightEngine().getLayerListener(LightLayer.SKY);
		var block = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
		for (int i = 0; i < world.sections; i++) {
			var section = chunk.getSection(i);
			var place = SectionPos.of(chunk.getPos(), world.bottom + i);
			found.add(i, section.hasOnlyAir() ? null : section.getStates(), section.getBiomes());
			found.skyLight[i] = sky.getDataLayerData(place);
			found.blockLight[i] = block.getDataLayerData(place);
		}
		return found;
	}

	/** @return empty if the chunk is not finished */
	static Optional<ChunkBlocks> of(CompoundTag chunk, World world) {
		// 26.4 writes it in small letters
		if (!chunk.getStringOr("status", chunk.getStringOr("Status", "")).endsWith("full")
				|| !chunk.getBooleanOr(SerializableChunkData.IS_LIGHT_ON_TAG, false)) {
			return Optional.empty();
		}
		var found = new ChunkBlocks(world, new ChunkPos(chunk.getIntOr(SerializableChunkData.X_POS_TAG, 0),
				chunk.getIntOr(SerializableChunkData.Z_POS_TAG, 0)));
		var containers = ChunkBiomes.containers(world.biomes);
		var biomeCodec = ChunkBiomes.codec(containers);
		chunk.getListOrEmpty(SerializableChunkData.SECTIONS_TAG).compoundStream().forEach(section -> {
			int place = section.getByteOr("Y", (byte) 0) - world.bottom;
			if (place < 0 || place >= world.sections) {
				return;
			}
			var states = section.getCompound("block_states")
					.map(all -> containers.blockStatesContainerCodec().parse(NbtOps.INSTANCE, all).getOrThrow())
					.filter(all -> all.maybeHas(state -> !state.isAir())).orElse(null);
			var biomes = section.getCompound("biomes").map(all -> biomeCodec.parse(NbtOps.INSTANCE, all).getOrThrow()).orElse(null);
			found.add(place, states, biomes);
			found.skyLight[place] = light(section, SerializableChunkData.SKY_LIGHT_TAG);
			found.blockLight[place] = light(section, SerializableChunkData.BLOCK_LIGHT_TAG);
		});
		return Optional.of(found);
	}

	private static DataLayer light(CompoundTag section, String name) {
		return section.getByteArray(name).map(DataLayer::new).orElse(null);
	}

	private void add(int section, PalettedContainerRO<BlockState> blocks, PalettedContainerRO<Holder<Biome>> biomes) {
		this.blocks[section] = blocks;
		this.biomes[section] = biomes;
		end = blocks == null ? end : section + 1;
	}

	ChunkPos pos() {
		return pos;
	}

	@Override
	public int height() {
		return world.sections << SECTION_BITS;
	}

	@Override
	public int state(int x, int y, int z) {
		var section = blocks[y >> SECTION_BITS];
		return section == null ? ChunkScan.AIR : Block.getId(section.get(x, y & IN_SECTION, z));
	}

	/** Minecraft stores blocks in the same order. */
	@Override
	public void read(int section, Layers to) {
		if (blocks[section] == null) {
			to.fill(ChunkScan.AIR);
		} else if (blocks[section] instanceof PalettedContainer<BlockState> stored) {
			var data = stored.data;
			// First the blocks: the palette may only become longer meanwhile, and what is missing is noticed
			data.storage().unpack(to.blocks);
			if (data.palette() instanceof GlobalPalette) {
				to.sortOut();
				return;
			}
			to.begin(data.palette().getSize());
			for (int i = 0; i < to.count; i++) {
				to.states[i] = Block.getId(data.palette().valueFor(i));
			}
		} else {
			ChunkScan.Blocks.super.read(section, to);
		}
	}

	@Override
	public int light(int x, int y, int z) {
		return sky(x, y, z) << SECTION_BITS | light(blockLight[y >> SECTION_BITS], x, y, z);
	}

	/** Minecraft leaves out sections that are as light as the lowest layer of the one above. */
	private int sky(int x, int y, int z) {
		int section = y >> SECTION_BITS;
		if (!world.hasSky || skyLight[section] != null) {
			return light(skyLight[section], x, y, z);
		}
		while (++section < skyLight.length) {
			if (skyLight[section] != null) {
				return skyLight[section].get(x, 0, z);
			}
		}
		return IN_SECTION;
	}

	private static int light(DataLayer layer, int x, int y, int z) {
		return layer == null ? DARK : layer.get(x, y & IN_SECTION, z);
	}

	@Override
	public int biome(int x, int y, int z) {
		return world.number(places.at(x, y, z));
	}

	@Override
	public boolean isSky(int section) {
		return section >= end;
	}
}
