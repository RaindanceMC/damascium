package de.raindancer118.damascium.ground;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import sun.misc.Unsafe;

/** Minecraft's own worlds without a server: biomes, stone, water and surface of any chunk, the way its generator makes them. */
final class Globe {
	private static final RegistryAccess.Frozen REGISTRIES = load();
	private static final PalettedContainerFactory SECTIONS = PalettedContainerFactory.create(REGISTRIES);

	final long seed;
	final NoiseBasedChunkGenerator generator;
	final RandomState random;
	final LevelHeightAccessor height;
	private final StructureManager structures;

	static Globe overworld(long seed) {
		return new Globe(preset(WorldPresets.NORMAL, LevelStem.OVERWORLD), seed, List.of());
	}

	static Globe nether(long seed) {
		return new Globe(preset(WorldPresets.NORMAL, LevelStem.NETHER), seed, List.of());
	}

	static Globe end(long seed) {
		return new Globe(preset(WorldPresets.NORMAL, LevelStem.END), seed, List.of());
	}

	static Globe amplified(long seed) {
		return new Globe(preset(WorldPresets.AMPLIFIED, LevelStem.OVERWORLD), seed, List.of());
	}

	/** Shapes that Minecraft brings along, but only uses if a data pack asks for them. */
	static Globe shaped(ResourceKey<NoiseGeneratorSettings> shape, long seed) {
		var stem = preset(WorldPresets.NORMAL, LevelStem.OVERWORLD);
		var settings = REGISTRIES.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(shape);
		return new Globe(new LevelStem(stem.type(), new NoiseBasedChunkGenerator(stem.generator().getBiomeSource(), settings)), seed,
				List.of());
	}

	/** An overworld like one from a data pack or another mod. */
	static Globe changed(UnaryOperator<NoiseRouter> change, long seed) {
		var stem = preset(WorldPresets.NORMAL, LevelStem.OVERWORLD);
		var from = ((NoiseBasedChunkGenerator) stem.generator()).generatorSettings().value();
		var settings = new NoiseGeneratorSettings(from.noiseSettings(), from.defaultBlock(), from.defaultFluid(),
				change.apply(from.noiseRouter()), from.surfaceRule(), from.spawnTarget(), from.seaLevel(), from.disableMobGeneration(),
				from.aquifersEnabled(), from.oreVeinsEnabled(), from.useLegacyRandomSource());
		return new Globe(
				new LevelStem(stem.type(), new NoiseBasedChunkGenerator(stem.generator().getBiomeSource(), Holder.direct(settings))), seed,
				List.of());
	}

	/** Every chunk has something standing in and around it that the ground makes room for. */
	static Globe inhabited(long seed) {
		return new Globe(preset(WorldPresets.NORMAL, LevelStem.OVERWORLD), seed,
				List.of(BuiltinStructures.VILLAGE_PLAINS, BuiltinStructures.STRONGHOLD, BuiltinStructures.ANCIENT_CITY,
						BuiltinStructures.TRIAL_CHAMBERS));
	}

	/** Before anything else of Minecraft is touched. */
	static void prepare() {
		assert REGISTRIES != null;
	}

	private static LevelStem preset(ResourceKey<WorldPreset> preset, ResourceKey<LevelStem> dimension) {
		return REGISTRIES.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(preset).value().createWorldDimensions().dimensions()
				.get(dimension);
	}

	private Globe(LevelStem stem, long seed, List<ResourceKey<Structure>> inhabitants) {
		this.seed = seed;
		generator = (NoiseBasedChunkGenerator) stem.generator();
		var type = stem.type().value();
		height = LevelHeightAccessor.create(type.minY(), type.height());
		random = RandomState.create(generator.generatorSettings().value(), REGISTRIES.lookupOrThrow(Registries.NOISE), seed);
		var kinds = inhabitants.stream().map(REGISTRIES.lookupOrThrow(Registries.STRUCTURE)::getValueOrThrow).toList();
		structures = new StructureManager(null, new WorldOptions(0, false, false), null) {
			@Override
			public List<StructureStart> startsForStructure(ChunkPos chunk, Predicate<Structure> wanted) {
				return kinds.isEmpty() ? List.of() : List.of(start(kinds, chunk, seed));
			}
		};
	}

	private static StructureStart start(List<Structure> kinds, ChunkPos chunk, long seed) {
		var random = new Random(chunk.pack() ^ seed);
		var pieces = new ArrayList<StructurePiece>();
		for (int i = random.nextInt(4); i >= 0; i--) {
			int x = chunk.getMinBlockX() + random.nextInt(40) - 20;
			int y = random.nextInt(140) - 50;
			int z = chunk.getMinBlockZ() + random.nextInt(40) - 20;
			pieces.add(new Piece(new BoundingBox(x, y, z, x + random.nextInt(20), y + random.nextInt(12), z + random.nextInt(20))));
		}
		return new StructureStart(kinds.get(random.nextInt(kinds.size())), chunk, 0, new PiecesContainer(pieces));
	}

	private static final class Piece extends StructurePiece {
		Piece(BoundingBox box) {
			super(StructurePieceType.JIGSAW, 0, box);
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
				BoundingBox box, ChunkPos chunk, BlockPos pivot) {}
	}

	private static RegistryAccess.Frozen load() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
				List.of(ServerPacksSource.createVanillaPackSource().fullResources()))) {
			var layers = RegistryLayer.createRegistryAccess();
			var tags = TagLoader.loadTagsForExistingRegistries(resources, layers.getLayer(RegistryLayer.STATIC));
			var known = TagLoader.buildUpdatedLookups(layers.getAccessForLoading(RegistryLayer.WORLDGEN), tags);
			var loaded = RegistryDataLoader.load(resources, known, RegistryDataLoader.WORLDGEN_REGISTRIES, Runnable::run).join();
			// Without them no cave can replace anything
			tags.forEach(Registry.PendingTags::apply);
			return layers.replaceFrom(RegistryLayer.WORLDGEN, loaded).compositeAccess();
		}
	}

	Registry<Biome> biomes() {
		return REGISTRIES.lookupOrThrow(Registries.BIOME);
	}

	Holder<Biome> biome(ResourceKey<Biome> name) {
		return biomes().getOrThrow(name);
	}

	ProtoChunk empty(int x, int z) {
		return new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, height, SECTIONS, null);
	}

	void addBiomes(ChunkAccess chunk) {
		generator.createBiomes(random, Blender.empty(), structures, chunk).join();
		((ProtoChunk) chunk).setPersistedStatus(ChunkStatus.BIOMES);
	}

	void addStone(ChunkAccess chunk) {
		generator.fillFromNoise(Blender.empty(), random, structures, chunk).join();
	}

	NoiseChunk noise(ChunkAccess chunk) {
		addBiomes(chunk);
		return chunk.getOrCreateNoiseChunk(known -> {
			throw new IllegalStateException();
		});
	}

	/** The chunks around it, which only have biomes. */
	Map<ChunkPos, ChunkAccess> around(ChunkAccess chunk) {
		var around = new ConcurrentHashMap<ChunkPos, ChunkAccess>();
		ChunkPos.rangeClosed(chunk.getPos(), 1).filter(place -> !place.equals(chunk.getPos())).forEach(place -> {
			var neighbor = empty(place.x(), place.z());
			addBiomes(neighbor);
			around.put(place, neighbor);
		});
		around.put(chunk.getPos(), chunk);
		return around;
	}

	void addSurface(ChunkAccess chunk, Map<ChunkPos, ChunkAccess> around) {
		var possible = new HashSet<Holder<Biome>>();
		around.values().forEach(near -> near.collectBiomesInPalette(possible));
		generator.buildSurface(chunk, new WorldGenerationContext(generator, height), random, structures, biomes(around),
				Blender.empty(), possible);
	}

	/** Those further away join the ones around it, as far as the caves ask for them. */
	void addCaves(ChunkAccess chunk, Map<ChunkPos, ChunkAccess> around) {
		var region = Region.of(chunk.getPos(), place -> around.computeIfAbsent(place, missing -> empty(missing.x(), missing.z())));
		generator.applyCarvers(region, seed, random, biomes(around), structures, chunk);
	}

	private BiomeManager biomes(Map<ChunkPos, ChunkAccess> around) {
		return new BiomeManager((x, y, z) -> around.get(new ChunkPos(QuartPos.toSection(x), QuartPos.toSection(z))).getNoiseBiome(x, y, z),
				BiomeManager.obfuscateSeed(seed));
	}

	/** Without a level behind it, so it only answers what is overridden here. */
	private static final class Region extends WorldGenRegion {
		private ChunkPos center;
		private Function<ChunkPos, ChunkAccess> chunks;

		private Region() {
			super(null, null, null, null);
		}

		static Region of(ChunkPos center, Function<ChunkPos, ChunkAccess> chunks) {
			try {
				var unsafe = Unsafe.class.getDeclaredField("theUnsafe");
				unsafe.setAccessible(true);
				var region = (Region) ((Unsafe) unsafe.get(null)).allocateInstance(Region.class);
				region.center = center;
				region.chunks = chunks;
				return region;
			} catch (ReflectiveOperationException impossible) {
				throw new IllegalStateException(impossible);
			}
		}

		@Override
		public ChunkAccess getChunk(int x, int z) {
			return chunks.apply(new ChunkPos(x, z));
		}

		@Override
		public RegistryAccess registryAccess() {
			return REGISTRIES;
		}

		@Override
		public ChunkPos getCenter() {
			return center;
		}

		@Override
		public boolean isOldChunkAround(ChunkPos place, int range) {
			return false;
		}
	}
}
