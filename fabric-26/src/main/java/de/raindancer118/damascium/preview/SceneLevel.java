package de.raindancer118.damascium.preview;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.ticks.LevelChunkTicks;

/** {@link Scene} as a world for the renderer. Nothing in it moves by itself, and nothing makes a sound. */
public final class SceneLevel extends ClientLevel {
	/** Up to how many chunks away the rain asks how high the ground is. A beacon does that anywhere. */
	private static final int KNOWN = 2;

	final Scene scene;
	private final SceneChunks chunks;
	private final List<Entity> entities = new ArrayList<>();
	private final Holder<Biome>[] biomes;
	private final LevelChunkSection solid;
	private final LevelChunkSection air;
	private final SceneConnection connection;

	@SuppressWarnings("unchecked")
	SceneLevel(SceneConnection connection, Scene scene, LevelExtractor extractor) {
		super(connection, new ClientLevelData(Difficulty.PEACEFUL, false, false), Level.OVERWORLD,
				connection.registryAccess().lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.OVERWORLD), 2, 2,
				extractor,
				Scene.SEA + 1);
		this.connection = connection;
		this.scene = scene;
		chunks = new SceneChunks(this);
		var known = registryAccess().lookupOrThrow(Registries.BIOME);
		biomes = new Holder[] {known.getOrThrow(Biomes.PLAINS), known.getOrThrow(Biomes.FOREST), known.getOrThrow(Biomes.SNOWY_SLOPES)};
		solid = new LevelChunkSection(states(Blocks.STONE.defaultBlockState()), biomes(biomes[0]));
		air = new LevelChunkSection(states(Blocks.AIR.defaultBlockState()), biomes(biomes[0]));
	}

	private PalettedContainer<BlockState> states(BlockState state) {
		return new PalettedContainer<>(state, palettedContainerFactory().blockStatesStrategy());
	}

	private PalettedContainer<Holder<Biome>> biomes(Holder<Biome> biome) {
		return new PalettedContainer<>(biome, palettedContainerFactory().biomeStrategy());
	}

	/** Takes long enough to do it on another thread. */
	LevelChunk build(int x, int z) {
		var column = scene.column(x, z);
		var sections = new LevelChunkSection[getSectionsCount()];
		var tiles = new ArrayList<BlockPos>();
		var kinds = kinds(column);
		for (int i = 0; i < sections.length; i++) {
			var blocks = column.blocks(i);
			sections[i] = blocks == null ? air
					: column.isSolid(i) ? solid : section(blocks, kinds, SectionPos.of(x, getMinSectionY() + i, z), tiles);
		}
		var chunk = new LevelChunk(this, new ChunkPos(x, z), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0,
				sections, null, null);
		if (Math.max(Math.abs(x), Math.abs(z)) <= KNOWN || !tiles.isEmpty()) {
			Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.WORLD_SURFACE));
		}
		for (var pos : tiles) {
			var state = chunk.getBlockState(pos);
			var tile = ((EntityBlock) state.getBlock()).newBlockEntity(pos, state);
			if (tile != null) {
				tile.setLevel(this);
				chunk.getBlockEntities().put(pos, tile);
			}
		}
		chunks.light.add(column, sections.length, getMinSectionY());
		return chunk;
	}

	/** @return the biomes of any section in there, because they do not depend on the height */
	private PalettedContainer<Holder<Biome>> kinds(SceneColumn column) {
		var kinds = biomes(biomes[column.kind(0, 0).ordinal()]);
		// From 26.4 on a chunk has one for every block
		int size = palettedContainerFactory().biomeStrategy().entryCount() == 4096 ? 16 : 4;
		for (int z = 0; z < size; z++) {
			for (int x = 0; x < size; x++) {
				var kind = biomes[column.kind(x * 4 / size << 2, z * 4 / size << 2).ordinal()];
				if (kind != kinds.get(x, 0, z)) {
					for (int y = 0; y < size; y++) {
						kinds.getAndSetUnchecked(x, y, z, kind);
					}
				}
			}
		}
		return kinds;
	}

	private LevelChunkSection section(BlockState[] blocks, PalettedContainer<Holder<Biome>> kinds, SectionPos at, List<BlockPos> tiles) {
		var states = states(Blocks.AIR.defaultBlockState());
		for (int i = 0; i < blocks.length; i++) {
			var state = blocks[i];
			if (!state.isAir()) {
				states.getAndSetUnchecked(i & 15, i >> 8, i >> 4 & 15, state);
				if (state.hasBlockEntity()) {
					tiles.add(at.origin().offset(i & 15, i >> 8, i >> 4 & 15));
				}
			}
		}
		return new LevelChunkSection(states, kinds);
	}

	void add(LevelChunk chunk) {
		chunks.add(chunk);
		for (var tile : chunk.getBlockEntities().values()) {
			if (tile instanceof BeaconBlockEntity beacon) {
				Props.raise(beacon);
			}
		}
	}

	boolean has(int x, int z) {
		return chunks.has(x, z);
	}

	/** @param time of the day, which does not go on */
	void light(long time, float rain) {
		connection.setTime(this, time);
		setRainLevel(rain);
		environmentAttributes().invalidateTickCache();
		updateSkyBrightness();
	}

	/** Those in the game are kept by number and tick. Here they are only drawn. */
	void add(Entity entity) {
		// The player has the first one
		entity.setId(entities.size() + 2);
		entities.add(entity);
	}

	@Override
	public Iterable<Entity> entitiesForRendering() {
		return entities == null ? List.of() : entities;
	}

	@Override
	public ClientChunkCache getChunkSource() {
		return chunks == null ? super.getChunkSource() : chunks;
	}

	/** Minecraft would ask its own store of chunks, which is empty. Up to 26.1.2 this overrides nothing, the weather asks right there. */
	public Biome.Precipitation getPrecipitationAt(BlockPos pos) {
		return getBiome(pos).value().getPrecipitationAt(pos, getSeaLevel());
	}

	@Override
	public void playSeededSound(Entity except, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume,
			float pitch, long seed) {}

	@Override
	public void playSeededSound(Entity except, Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch,
			long seed) {}

	@Override
	public void playLocalSound(Entity entity, SoundEvent sound, SoundSource source, float volume, float pitch) {}

	@Override
	public void playLocalSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch,
			boolean delayed) {}
}
