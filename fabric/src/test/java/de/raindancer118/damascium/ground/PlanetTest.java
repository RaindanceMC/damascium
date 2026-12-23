package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.junit.jupiter.api.Test;

/**
 * Every block, height, biome and place where water has to flow of many chunks, compared with what Minecraft 1.21.1 makes without any mod.
 * {@code -Dground.write=true} writes the list down anew. Only ever do that without the mixins of {@code ground}.
 */
class PlanetTest {
	private static final Path LIST = Path.of("src/test/resources/ground/minecraft-1.21.1.txt");
	private static final Heightmap.Types[] HEIGHTS = {Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG};
	private static final Map<BlockState, Long> NAMES = new HashMap<>();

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

	private static List<String> chunks(String name, Planet planet, int count) {
		var random = new Random(planet.seed);
		var lines = new ArrayList<String>();
		for (int i = 0; i < count; i++) {
			// Around the middle, far out, and where numbers get large
			int far = i % 10 == 0 ? 1_800_000 : i % 3 == 0 ? 200 : 20_000;
			int x = random.nextInt(2 * far) - far;
			int z = random.nextInt(2 * far) - far;
			var chunk = planet.empty(x, z);
			planet.addBiomes(chunk);
			planet.addStone(chunk);
			var stone = print(chunk);
			planet.addSurface(chunk, planet.around(chunk));
			lines.add("%s %d %d %d: %s | %s".formatted(name, planet.seed, x, z, stone, print(chunk)));
		}
		return lines;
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
		if (Boolean.getBoolean("ground.write")) {
			Files.createDirectories(LIST.getParent());
			Files.write(LIST, lines);
		}
		var expected = Files.readAllLines(LIST);
		assertTrue(expected.size() > 600);
		for (int i = 0; i < expected.size(); i++) {
			assertEquals(expected.get(i), lines.get(i));
		}
		assertEquals(expected.size(), lines.size());
	}
}
