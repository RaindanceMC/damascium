package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Given;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.core.SectionPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;

/** Nine chunks of a world that needs no server and no window. Their classes are Minecraft's, only created without their constructors. */
final class Place {
	static final int LOWEST = -2;
	static final int SECTIONS = 4;
	private static final Strategy<BlockState> STATES = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);

	private static final class World extends Lit {
		private Place place;

		@Override
		boolean isNether() {
			return place.isNether;
		}

		@Override
		public LevelLightEngine getLightEngine() {
			return place.light;
		}

		@Override
		public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
			return place.at(x, z);
		}

		@Override
		public ClientChunkCache getChunkSource() {
			return place.source;
		}

		@Override
		protected Holder<Biome> anywhere() {
			return place.biomes.getFirst();
		}

		@Override
		public int getMinY() {
			return LOWEST * 16;
		}

		@Override
		public int getHeight() {
			return SECTIONS * 16;
		}

		/** Minecraft asks the options of the running game for the radius, there is none here. */
		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			int red = 0;
			int green = 0;
			int blue = 0;
			int radius = place.blend;
			for (int z = pos.getZ() - radius; z <= pos.getZ() + radius; z++) {
				for (int x = pos.getX() - radius; x <= pos.getX() + radius; x++) {
					int color = resolver.getColor(biomeOf(x, pos.getY(), z), x, z);
					red += ARGB.red(color);
					green += ARGB.green(color);
					blue += ARGB.blue(color);
				}
			}
			int count = (2 * radius + 1) * (2 * radius + 1);
			return ARGB.color(red / count, green / count, blue / count);
		}
	}

	private static final class Source extends ClientChunkCache {
		private Place place;

		private Source() {
			super(null, 0);
		}

		@Override
		public LevelChunk getChunk(int x, int z, ChunkStatus status, boolean load) {
			return place.at(x, z);
		}
	}

	private static final class Light extends LevelLightEngine {
		private Layer sky;
		private Layer block;
		private Set<Long> dark;

		private Light() {
			super(null, false, false);
		}

		@Override
		public LayerLightEventListener getLayerListener(LightLayer layer) {
			return layer == LightLayer.SKY ? sky : block;
		}

		@Override
		public boolean lightOnInColumn(long column) {
			return !dark.contains(column);
		}
	}

	/** Where there is no data the engine still has an answer. */
	private record Layer(Map<Long, DataLayer> data) implements LayerLightEventListener {
		@Override
		public DataLayer getDataLayerData(SectionPos pos) {
			return data.get(pos.asLong());
		}

		@Override
		public int getLightValue(BlockPos pos) {
			var layer = data.get(SectionPos.asLong(pos));
			return layer == null ? pos.getX() + 3 * pos.getY() + 5 * pos.getZ() & 15
					: layer.get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		}

		@Override
		public void checkBlock(BlockPos pos) {}

		@Override
		public boolean hasLightWork() {
			return false;
		}

		@Override
		public int runLightUpdates() {
			return 0;
		}

		@Override
		public void updateSectionStatus(SectionPos pos, boolean empty) {}

		@Override
		public void setLightEnabled(ChunkPos pos, boolean enabled) {}

		@Override
		public void propagateLightSources(ChunkPos pos) {}
	}

	final World level = Bare.make(World.class);
	/** By row, null where the world is not loaded. */
	final LevelChunk[] chunks = new LevelChunk[9];
	final int x;
	final int z;
	final int blend;
	private final List<Holder<Biome>> biomes;
	private final boolean isNether;
	private final Light light = Bare.make(Light.class);
	private final Source source = Bare.make(Source.class);

	/**
	 * @param kinds what the sections are made of
	 * @param filled how much of them, 0 for each kind once and with air around it
	 */
	Place(Random random, List<BlockState> kinds, double filled, List<Holder<Biome>> biomes) {
		this.biomes = biomes;
		x = random.nextInt(-1000, 1000);
		z = random.nextInt(-1000, 1000);
		blend = random.nextInt(8);
		isNether = !random.nextBoolean();
		level.place = this;
		source.place = this;
		light.dark = new HashSet<>();
		light.sky = new Layer(new HashMap<>());
		light.block = new Layer(new HashMap<>());
		var known = new IdMapper<Holder<Biome>>();
		biomes.forEach(known::add);
		var strategy = Strategy.createForBiomes(known);
		boolean oneBiome = random.nextInt(3) == 0;
		for (int column = 0; column < 9; column++) {
			int chunkX = x + column % 3 - 1;
			int chunkZ = z + column / 3 - 1;
			for (int y = LOWEST - 1; y <= LOWEST + SECTIONS; y++) {
				lit(random, light.sky, SectionPos.asLong(chunkX, y, chunkZ));
				lit(random, light.block, SectionPos.asLong(chunkX, y, chunkZ));
			}
			// Sections get built once the chunks beside them are there
			if (column % 2 == 0 && column != 4 && random.nextInt(6) == 0) {
				continue;
			}
			var sections = new LevelChunkSection[SECTIONS];
			var blockEntities = new HashMap<BlockPos, BlockEntity>();
			for (int i = 0; i < SECTIONS; i++) {
				sections[i] = new LevelChunkSection(
						blocks(random, kinds, filled, blockEntities, new BlockPos(chunkX << 4, LOWEST + i << 4, chunkZ << 4)),
						biomes(random, strategy, oneBiome ? 0 : random.nextInt(3)));
			}
			var chunk = Bare.make(LevelChunk.class);
			Bare.put(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(chunkX, chunkZ));
			Bare.put(chunk, ChunkAccess.class, "levelHeightAccessor", level);
			Bare.put(chunk, ChunkAccess.class, "sections", sections);
			Bare.put(chunk, ChunkAccess.class, "blockEntities", blockEntities);
			Bare.put(chunk, LevelChunk.class, "level", level);
			chunks[column] = chunk;
		}
	}

	/** Three quarters of it air, the rest a bit of everything that is drawn differently. */
	static List<BlockState> landscape(Random random) {
		var usual = new ArrayList<BlockState>();
		for (var block : List.of(Blocks.STONE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.GLOWSTONE)) {
			usual.addAll(IntStream.range(0, 4).mapToObj(i -> block.defaultBlockState()).toList());
		}
		for (var block : List.of(Blocks.WATER, Blocks.LAVA, Blocks.OAK_LEAVES, Blocks.SHORT_GRASS, Blocks.POPPY, Blocks.GLASS,
				Given.redGlass(), Blocks.ICE,
				Blocks.OAK_STAIRS, Blocks.OAK_FENCE, Blocks.VINE, Blocks.SEAGRASS)) {
			var states = block.getStateDefinition().getPossibleStates();
			IntStream.range(0, 3).forEach(i -> usual.add(states.get(random.nextInt(states.size()))));
		}
		usual.addAll(IntStream.range(0, usual.size() * 3).mapToObj(i -> Blocks.AIR.defaultBlockState()).toList());
		return usual;
	}

	/** Some with colours of their own. */
	static List<Holder<Biome>> biomes(Random random) {
		return IntStream.range(0, 9).mapToObj(i -> biome(random)).toList();
	}

	private static Holder<Biome> biome(Random random) {
		var modifiers = BiomeSpecialEffects.GrassColorModifier.values();
		var effects = new BiomeSpecialEffects.Builder().waterColor(random.nextInt(1 << 24)).foliageColorOverride(random.nextInt(1 << 24))
				.dryFoliageColorOverride(random.nextInt(1 << 24)).grassColorOverride(random.nextInt(1 << 24))
				.grassColorModifier(modifiers[random.nextInt(modifiers.length)]).build();
		return Holder.direct(new Biome.BiomeBuilder().hasPrecipitation(true).temperature(0.5F).downfall(0.5F).specialEffects(effects)
				.mobSpawnSettings(MobSpawnSettings.EMPTY)
				.generationSettings(BiomeGenerationSettings.EMPTY).build());
	}

	private static void lit(Random random, Layer layer, long section) {
		switch (random.nextInt(8)) {
			case 0 -> {
			}
			case 1 -> layer.data.put(section, new DataLayer(random.nextInt(16)));
			default -> {
				var data = new byte[DataLayer.SIZE];
				random.nextBytes(data);
				layer.data.put(section, new DataLayer(data));
			}
		}
	}

	private static PalettedContainer<BlockState> blocks(Random random, List<BlockState> kinds, double filled,
			Map<BlockPos, BlockEntity> blockEntities, BlockPos start) {
		var states = new PalettedContainer<>(Blocks.AIR.defaultBlockState(), STATES);
		if (filled > 0 && random.nextInt(12) == 0) {
			return states;
		}
		for (int i = 0; i < 4096; i++) {
			int number = (i >> 9 & 7) << 6 | (i >> 5 & 7) << 3 | i >> 1 & 7;
			if (filled == 0 ? (i & 0x111) != 0 || number >= kinds.size() : random.nextDouble() >= filled) {
				continue;
			}
			var state = kinds.get(filled == 0 ? number : random.nextInt(kinds.size()));
			states.set(i & 15, i >> 8, i >> 4 & 15, state);
			if (state.getBlock() instanceof EntityBlock block) {
				var pos = start.offset(i & 15, i >> 8, i >> 4 & 15);
				try {
					var blockEntity = block.newBlockEntity(pos, state);
					if (blockEntity != null) {
						blockEntities.put(pos, blockEntity);
					}
				} catch (NullPointerException | LinkageError needsServer) {
					// Vaults want to know about items, which only a server tells
				}
			}
		}
		return states;
	}

	/** @param kind one everywhere, a border through the section, or all mixed up */
	private PalettedContainer<Holder<Biome>> biomes(Random random, Strategy<Holder<Biome>> strategy, int kind) {
		var container = new PalettedContainer<>(biomes.get(kind == 0 ? 0 : random.nextInt(biomes.size())), strategy);
		var other = biomes.get(random.nextInt(biomes.size()));
		int border = random.nextInt(32);
		int side = Sections.BIOMES;
		for (int i = 0; i < side * side * side && kind > 0; i++) {
			int x = i % side;
			int z = i / side % side;
			if (kind == 2 || (x + z) * 16 / side > border) {
				container.set(x, i / (side * side), z, kind == 2 ? biomes.get(random.nextInt(biomes.size())) : other);
			}
		}
		return container;
	}

	private LevelChunk at(int chunkX, int chunkZ) {
		int column = (chunkZ - z + 1) * 3 + chunkX - x + 1;
		return Math.abs(chunkX - x) > 1 || Math.abs(chunkZ - z) > 1 ? null : chunks[column];
	}

	/** Whether the server sent the light of a column. */
	void light(int column, boolean on) {
		long node = SectionPos.getZeroNode(x + column % 3 - 1, z + column / 3 - 1);
		if (on) {
			light.dark.remove(node);
		} else {
			light.dark.add(node);
		}
	}

	/** What Minecraft reads the section from. */
	RenderSectionRegion copy(int y) {
		var sections = new SectionCopy[27];
		for (int column = 0; column < 9; column++) {
			var chunk = chunks[column];
			if (chunk == null) {
				chunk = Bare.make(EmptyLevelChunk.class);
				Bare.put(chunk, ChunkAccess.class, "blockEntities", Map.of());
				Bare.put(chunk, LevelChunk.class, "level", level);
			}
			for (int offset = -1; offset <= 1; offset++) {
				sections[RenderSectionRegion.index(0, 0, 0, column % 3, offset + 1, column / 3)] = new SectionCopy(chunk,
						y + offset - LOWEST);
			}
		}
		return new RenderSectionRegion(level, x - 1, y - 1, z - 1, sections);
	}
}
