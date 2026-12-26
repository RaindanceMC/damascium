package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.junit.jupiter.api.Test;

/**
 * Every block, height, biome, cave and place where water has to flow of many chunks, compared with what Minecraft 1.21.1 makes without any
 * mod. {@code -Dground.write=true} writes the list down anew. Only ever do that without the mixins of {@code ground}.
 */
class PlanetTest {
	private static final Path LIST = Path.of("src/test/resources/ground/minecraft-1.21.1.txt");
	private static final Heightmap.Types[] HEIGHTS = {Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG};
	private static final Map<BlockState, Long> NAMES = new ConcurrentHashMap<>();

	private static long hash(long hash, long value) {
		return (hash ^ value) * 0x100000001b3L ^ hash >>> 29;
	}

	private static long name(BlockState state) {
		return NAMES.computeIfAbsent(state, key -> {
			long hash = 118;
			for (byte letter : key.toString().getBytes(StandardCharsets.UTF_8)) {
				hash = hash(hash, letter);
			}
			return hash;
		});
	}

	private static String print(ChunkAccess chunk) {
		long blocks = 1;
		long biomes = 1;
		long flowing = 1;
		for (var section : chunk.getSections()) {
			for (int i = 0; i < 4096; i++) {
				blocks = hash(blocks, name(section.getBlockState(i & 15, i >> 8, i >> 4 & 15)));
			}
			for (int i = 0; i < 64; i++) {
				biomes = hash(biomes, section.getNoiseBiome(i & 3, i >> 4, i >> 2 & 3).getRegisteredName().hashCode());
			}
		}
		for (var places : chunk.getPostProcessing()) {
			flowing = hash(flowing, places == null ? 0 : places.hashCode());
		}
		long heights = 1;
		for (var type : HEIGHTS) {
			for (long value : chunk.getOrCreateHeightmapUnprimed(type).getRawData()) {
				heights = hash(heights, value);
			}
		}
		return "%016x %016x %016x %016x".formatted(blocks, heights, flowing, biomes);
	}

	private static String print(String name, Planet planet, ChunkAccess chunk, Map<ChunkPos, ChunkAccess> around) {
		return print(name, planet, chunk, around, false);
	}

	private static String print(String name, Planet planet, ChunkAccess chunk, Map<ChunkPos, ChunkAccess> around, boolean isForgetful) {
		forget(chunk, isForgetful);
		planet.addStone(chunk);
		var stone = print(chunk);
		forget(chunk, isForgetful);
		planet.addSurface(chunk, around);
		var surface = print(chunk);
		forget(chunk, isForgetful);
		planet.addCaves(chunk, around);
		long caves = 1;
		for (long value : ((ProtoChunk) chunk).getOrCreateCarvingMask(GenerationStep.Carving.AIR).toArray()) {
			caves = hash(caves, value);
		}
		return "%s %d %d %d: %s | %s | %s %016x".formatted(name, planet.seed, chunk.getPos().x, chunk.getPos().z, stone, surface,
				print(chunk), caves);
	}

	private static void forget(ChunkAccess chunk, boolean isForgetful) {
		assertNotNull(chunk.noiseChunk);
		if (isForgetful) {
			chunk.noiseChunk = null;
		}
	}

	private static List<String> chunks(String name, Planet planet, int count) {
		var random = new Random(planet.seed);
		var places = new ArrayList<ChunkPos>();
		for (int i = 0; i < count; i++) {
			// Around the middle, far out, and where numbers get large
			int far = i % 10 == 0 ? 1_800_000 : i % 3 == 0 ? 200 : 20_000;
			places.add(new ChunkPos(random.nextInt(2 * far) - far, random.nextInt(2 * far) - far));
		}
		return places.parallelStream().map(place -> {
			var chunk = planet.empty(place.x, place.z);
			planet.addBiomes(chunk);
			return print(name, planet, chunk, planet.around(chunk));
		}).toList();
	}

	/** Side by side: while one gets its surface and caves, its neighbors get their stone. */
	private static List<String> square(String name, Planet planet, int size) {
		var chunks = new ConcurrentHashMap<ChunkPos, ChunkAccess>();
		IntStream.range(0, (size + 2) * (size + 2)).parallel().forEach(i -> {
			var chunk = planet.empty(i % (size + 2) - 1, i / (size + 2) - 1);
			planet.addBiomes(chunk);
			chunks.put(chunk.getPos(), chunk);
		});
		return IntStream.range(0, size * size).parallel()
				.mapToObj(i -> print(name, planet, chunks.get(new ChunkPos(i % size, i / size)), chunks)).toList();
	}

	@Test
	void nobodyNeedsTheNoiseAfterTheCaves() {
		var planet = Planet.overworld(118);
		var chunk = planet.empty(3, 4);
		planet.addBiomes(chunk);
		print("overworld", planet, chunk, planet.around(chunk));
		assertNull(chunk.noiseChunk);
	}

	@Test
	void whoForgetsTheNoiseGetsTheSameAgain() {
		var random = new Random(12);
		for (var planet : List.of(Planet.overworld(118), Planet.inhabited(7), Planet.nether(118))) {
			random.ints(20, -20_000, 20_000).parallel().forEach(place -> {
				var lines = Stream.of(false, true).map(isForgetful -> {
					var chunk = planet.empty(place, 3 * place);
					planet.addBiomes(chunk);
					return print("any", planet, chunk, planet.around(chunk), isForgetful);
				}).toList();
				assertEquals(lines.getFirst(), lines.getLast());
			});
		}
	}

	/** Otherwise the comparison would be one of Minecraft with itself. */
	@Test
	void isMadeByDamascium() throws ClassNotFoundException {
		Planet.prepare();
		Class.forName(ChunkStatusTasks.class.getName());
		assertTrue(ParallelSurface.IS_UNCHANGED);
		assertTrue(SurfaceCover.IS_UNCHANGED);
		assertTrue(NoiseFill.IS_UNCHANGED);
	}

	@Test
	void isTheWorldOfMinecraft() throws IOException {
		var lines = new ArrayList<String>();
		lines.addAll(chunks("overworld", Planet.overworld(118), 160));
		lines.addAll(chunks("overworld", Planet.overworld(-7_000_000_000_001L), 160));
		lines.addAll(chunks("inhabited", Planet.inhabited(7), 100));
		lines.addAll(chunks("amplified", Planet.amplified(7), 40));
		lines.addAll(chunks("caves", Planet.shaped(NoiseGeneratorSettings.CAVES, 7), 30));
		lines.addAll(chunks("islands", Planet.shaped(NoiseGeneratorSettings.FLOATING_ISLANDS, 7), 30));
		lines.addAll(chunks("nether", Planet.nether(118), 60));
		lines.addAll(chunks("end", Planet.end(118), 60));
		lines.addAll(square("neighbors", Planet.overworld(7), 14));
		if (Boolean.getBoolean("ground.write")) {
			Files.createDirectories(LIST.getParent());
			Files.write(LIST, lines);
		}
		List<String> expected;
		try (var list = PlanetTest.class.getResourceAsStream("/ground/" + LIST.getFileName())) {
			expected = new String(list.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
		}
		assertTrue(expected.size() > 800);
		for (int i = 0; i < expected.size(); i++) {
			assertEquals(expected.get(i), lines.get(i));
		}
		assertEquals(expected.size(), lines.size());
	}
}
