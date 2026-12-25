package de.raindancer118.damascium.horizon;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;

/** A chunk of Minecraft as {@link ChunkScan} wants to see it, loaded or from the disk. */
final class ChunkBlocks implements ChunkScan.Blocks {
	/** What is the same for all chunks of a world. */
	record World(Registry<Biome> biomes, long zoomSeed, boolean hasSky, int bottom, int sections) {
		static World of(Level level) {
			return new World(level.registryAccess().registryOrThrow(Registries.BIOME), level.getBiomeManager().biomeZoomSeed,
					level.dimensionType().hasSkyLight(), level.getMinSection(), level.getSectionsCount());
		}

		/** @param biome may be one of the server, which has others with the same names, even in the same game */
		int number(Holder<Biome> biome) {
			int number = biomes.getId(biome.value());
			return number >= 0 ? number : biome.unwrapKey().map(name -> biomes.getId(biomes.get(name))).orElse(number);
		}
	}

	private static final int SECTION_BITS = 4;
	private static final int IN_SECTION = 15;
	private static final int DARK = 0;
	/** Biomes are stored for 4 blocks each way. */
	private static final int CELL_BITS = 2;
	private static final int HALF_CELL = 2;

	private final World world;
	private final ChunkPos pos;
	/** Of each section the blocks, null if it is empty. */
	private final PalettedContainerRO<BlockState>[] blocks;
	private final PalettedContainerRO<Holder<Biome>>[] biomes;
	/** Null where there is none. */
	private final DataLayer[] skyLight;
	private final DataLayer[] blockLight;
	private final BiomeManager places;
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
		places = new BiomeManager(this::cell, world.zoomSeed);
	}

	/** Has to be called while the chunk and its light are still there. What it holds may be read later. */
	static ChunkBlocks of(LevelChunk chunk, BlockAndTintGetter level, World world) {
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
		if (!chunk.getString("Status").endsWith("full") || !chunk.getBoolean(ChunkSerializer.IS_LIGHT_ON_TAG)) {
			return Optional.empty();
		}
		var found = new ChunkBlocks(world, new ChunkPos(chunk.getInt(ChunkSerializer.X_POS_TAG), chunk.getInt(ChunkSerializer.Z_POS_TAG)));
		var biomeCodec = ChunkSerializer.makeBiomeCodec(world.biomes);
		var sections = chunk.getList(ChunkSerializer.SECTIONS_TAG, Tag.TAG_COMPOUND);
		for (int i = 0; i < sections.size(); i++) {
			var section = sections.getCompound(i);
			int place = section.getByte("Y") - world.bottom;
			if (place < 0 || place >= world.sections) {
				continue;
			}
			var states = section.contains("block_states", Tag.TAG_COMPOUND)
					? ChunkSerializer.BLOCK_STATE_CODEC.parse(NbtOps.INSTANCE, section.getCompound("block_states")).getOrThrow()
					: null;
			var biomes = section.contains("biomes", Tag.TAG_COMPOUND)
					? biomeCodec.parse(NbtOps.INSTANCE, section.getCompound("biomes")).getOrThrow()
					: null;
			found.add(place, states == null || !states.maybeHas(state -> !state.isAir()) ? null : states, biomes);
			found.skyLight[place] = light(section, ChunkSerializer.SKY_LIGHT_TAG);
			found.blockLight[place] = light(section, ChunkSerializer.BLOCK_LIGHT_TAG);
		}
		return Optional.of(found);
	}

	private static DataLayer light(CompoundTag section, String name) {
		return section.contains(name, Tag.TAG_BYTE_ARRAY) ? new DataLayer(section.getByteArray(name)) : null;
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

	/** The biome of a block is that of one of the eight cells around it. Which one only matters if they differ. */
	@Override
	public int biome(int x, int y, int z) {
		var place = pos.getBlockAt(x, (world.bottom << SECTION_BITS) + y, z);
		int cellX = place.getX() - HALF_CELL >> CELL_BITS;
		int cellY = place.getY() - HALF_CELL >> CELL_BITS;
		int cellZ = place.getZ() - HALF_CELL >> CELL_BITS;
		var first = cell(cellX, cellY, cellZ);
		for (int i = 1; i < 8; i++) {
			if (cell(cellX + (i & 1), cellY + (i >> 1 & 1), cellZ + (i >> 2)) != first) {
				return world.number(places.getBiome(place));
			}
		}
		return world.number(first);
	}

	/** The chunks around it may not be there, so its own biomes go on across the border. */
	private Holder<Biome> cell(int x, int y, int z) {
		int fromX = pos.getMinBlockX() >> 2;
		int fromZ = pos.getMinBlockZ() >> 2;
		int fromY = world.bottom << 2;
		int height = Math.clamp(y, fromY, fromY + 4 * world.sections - 1) - fromY;
		var section = biomes[height >> 2];
		return section == null
				? world.biomes.getHolderOrThrow(Biomes.PLAINS)
				: section.get(Math.clamp(x - fromX, 0, 3), height & 3, Math.clamp(z - fromZ, 0, 3));
	}

	@Override
	public boolean isSky(int section) {
		return section >= end;
	}
}
