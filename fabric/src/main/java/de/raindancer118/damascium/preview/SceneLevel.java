package de.raindancer118.damascium.preview;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.ticks.LevelChunkTicks;

/** {@link Scene} as a world for the renderer. Nothing in it moves by itself, and nothing makes a sound. */
public final class SceneLevel extends ClientLevel {
	/** Up to how many chunks away the rain asks how high the ground is. A beacon does that anywhere. */
	private static final int KNOWN = 2;

	private final class Chunks extends ClientChunkCache {
		private final Map<Long, LevelChunk> chunks = new ConcurrentHashMap<>();
		private final SceneLight light = new SceneLight(this);

		private Chunks() {
			super(SceneLevel.this, 2);
		}

		@Override
		public LevelChunk getChunk(int x, int z, ChunkStatus status, boolean orEmpty) {
			var chunk = chunks.get(ChunkPos.asLong(x, z));
			return chunk != null || !orEmpty ? chunk : super.getChunk(x, z, status, true);
		}

		@Override
		public LevelLightEngine getLightEngine() {
			// Asked while the parent is not done yet
			return light == null ? super.getLightEngine() : light;
		}

		@Override
		public void onLightUpdate(LightLayer layer, SectionPos pos) {}

		@Override
		public int getLoadedChunksCount() {
			return chunks.size();
		}
	}

	final Scene scene;
	private final Chunks chunks;
	private final List<Entity> entities = new ArrayList<>();
	private final Holder<Biome>[] biomes;
	private final LevelChunkSection solid;
	private final LevelChunkSection air;

	@SuppressWarnings("unchecked")
	SceneLevel(SceneConnection connection, Scene scene, LevelRenderer renderer) {
		super(connection, new ClientLevelData(Difficulty.PEACEFUL, false, false), Level.OVERWORLD,
				connection.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(BuiltinDimensionTypes.OVERWORLD), 2,
				2,
				Minecraft.getInstance()::getProfiler, renderer, false, 0);
		this.scene = scene;
		chunks = new Chunks();
		var known = registries();
		biomes = new Holder[] {known.getHolderOrThrow(Biomes.PLAINS), known.getHolderOrThrow(Biomes.FOREST),
			known.getHolderOrThrow(Biomes.SNOWY_SLOPES)};
		solid = new LevelChunkSection(states(Blocks.STONE.defaultBlockState()), biomes(biomes[0]));
		air = new LevelChunkSection(states(Blocks.AIR.defaultBlockState()), biomes(biomes[0]));
	}

	private Registry<Biome> registries() {
		return registryAccess().registryOrThrow(Registries.BIOME);
	}

	private static PalettedContainer<BlockState> states(BlockState state) {
		return new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, state, PalettedContainer.Strategy.SECTION_STATES);
	}

	private PalettedContainer<Holder<Biome>> biomes(Holder<Biome> biome) {
		return new PalettedContainer<>(registries().asHolderIdMap(), biome, PalettedContainer.Strategy.SECTION_BIOMES);
	}

	/** Takes long enough to do it on another thread. */
	LevelChunk build(int x, int z) {
		var column = scene.column(x, z);
		var sections = new LevelChunkSection[getSectionsCount()];
		var tiles = new ArrayList<BlockPos>();
		for (int i = 0; i < sections.length; i++) {
			var blocks = column.blocks(i);
			sections[i] = blocks == null ? air
					: column.isSolid(i) ? solid : section(column, blocks, SectionPos.of(x, getMinSection() + i, z), tiles);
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
		chunks.light.add(column, sections.length, getMinSection());
		return chunk;
	}

	private LevelChunkSection section(Scene.Column column, BlockState[] blocks, SectionPos at, List<BlockPos> tiles) {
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
		var kinds = biomes(biomes[0]);
		for (int i = 0; i < 16; i++) {
			var kind = biomes[column.kind((i & 3) << 2, i >> 2 << 2).ordinal()];
			for (int y = 0; y < 4; y++) {
				kinds.getAndSetUnchecked(i & 3, y, i >> 2, kind);
			}
		}
		return new LevelChunkSection(states, kinds);
	}

	void add(LevelChunk chunk) {
		chunks.chunks.put(chunk.getPos().toLong(), chunk);
		for (var tile : chunk.getBlockEntities().values()) {
			if (tile instanceof BeaconBlockEntity beacon) {
				Props.raise(beacon);
			}
		}
	}

	boolean has(int x, int z) {
		return chunks.chunks.containsKey(ChunkPos.asLong(x, z));
	}

	/** Those in the game are kept by number and tick. Here they are only drawn. */
	void add(Entity entity) {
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

	@Override
	public void playSeededSound(Player player, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume,
			float pitch, long seed) {}

	@Override
	public void playSeededSound(Player player, Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch,
			long seed) {}

	@Override
	public void playLocalSound(Entity entity, SoundEvent sound, SoundSource source, float volume, float pitch) {}

	@Override
	public void playLocalSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch,
			boolean delayed) {}
}
