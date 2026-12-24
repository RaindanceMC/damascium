package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.Test;

class SingleBiomeTest {
	private static final int CHUNKS = 3;

	/** Biomes as large as a single corner and as large as several chunks, below, in and above the world. */
	@Test
	void findsTheBiomesOfMinecraft() {
		var ids = new IdMapper<Holder<Biome>>();
		List<Holder<Biome>> biomes = Stream.generate(() -> Holder.direct((Biome) null)).limit(3).toList();
		biomes.forEach(ids::add);
		var random = new Random(17);
		for (int round = 0; round < 28; round++) {
			int size = 1 << round % 7;
			long salt = random.nextLong();
			BiomeManager.NoiseBiomeSource source = (x, y, z) -> {
				long place = (Math.floorDiv(x, size) * 73856093L ^ Math.floorDiv(y, size) * 19349663L ^ Math.floorDiv(z, size) * 83492791L)
						* 0x9E3779B97F4A7C15L + salt;
				return biomes.get((int) Long.remainderUnsigned(place ^ place >>> 31, biomes.size()));
			};
			int west = random.nextInt(2001) - 1000, north = random.nextInt(2001) - 1000;
			var chunks = new HashMap<List<Integer>, ChunkAccess>();
			for (int i = 0; i < CHUNKS * CHUNKS; i++) {
				int x = west + i % CHUNKS, z = north + i / CHUNKS;
				chunks.put(List.of(x, z), Chunks.biomes(ids, source, x, z));
			}
			var minecraft = new BiomeManager((x, y, z) -> chunks.get(List.of(x >> 2, z >> 2)).getNoiseBiome(x, y, z), random.nextLong());
			int missingX = west + 1, missingZ = north + 1;
			int found = 0, blocks = 20_000;
			for (int i = 0; i < blocks; i++) {
				int x = (west << 4) + 4 + random.nextInt(16 * CHUNKS - 8), z = (north << 4) + 4 + random.nextInt(16 * CHUNKS - 8);
				var pos = new BlockPos(x, random.nextInt(120) - 44, z);
				var only = SingleBiome.find((chunkX, chunkZ) -> chunks.get(List.of(chunkX, chunkZ)), x, pos.getY(), z);
				if (only != null) {
					assertSame(minecraft.getBiome(pos), only, () -> pos + " with biomes of " + size);
					found++;
				}
				if (x >> 4 == missingX && z >> 4 == missingZ) {
					assertNull(SingleBiome.find(
							(chunkX, chunkZ) -> chunkX == missingX && chunkZ == missingZ ? null : chunks.get(List.of(chunkX, chunkZ)), x,
							pos.getY(), z), "nobody knows this chunk");
				}
			}
			if (size >= 64) {
				assertTrue(found > blocks / 2, found + " of " + blocks);
			}
		}
	}

	/** Minecraft starts with a container for the first biome and writes all the others into it. */
	@Test
	void keepsOnlyTheBiomesThatAreThere() {
		var ids = new IdMapper<Holder<Biome>>();
		List<Holder<Biome>> biomes = Stream.generate(() -> Holder.direct((Biome) null)).limit(20).toList();
		biomes.forEach(ids::add);
		var random = new Random(18);
		for (int round = 0; round < 2000; round++) {
			var filled = new PalettedContainer<>(ids, biomes.getFirst(), PalettedContainer.Strategy.SECTION_BIOMES);
			int kinds = 1 + random.nextInt(random.nextBoolean() ? 1 : 12), from = random.nextInt(biomes.size() - 12);
			var expected = new ArrayList<Holder<Biome>>();
			for (int cell = 0; cell < 64; cell++) {
				var biome = biomes.get(from + random.nextInt(kinds));
				filled.getAndSetUnchecked(cell & 3, cell >> 4, cell >> 2 & 3, biome);
				expected.add(biome);
			}
			var kept = SingleBiome.simplify(filled);
			boolean single = expected.stream().allMatch(biome -> biome == expected.getFirst());
			assertEquals(single ? 0 : filled.data.storage().getBits(), ((PalettedContainer<?>) kept).data.storage().getBits());
			for (int cell = 0; cell < 64; cell++) {
				assertSame(expected.get(cell), kept.get(cell & 3, cell >> 4, cell >> 2 & 3));
			}
			var before = filled.pack(ids, PalettedContainer.Strategy.SECTION_BIOMES);
			var after = kept.pack(ids, PalettedContainer.Strategy.SECTION_BIOMES);
			assertEquals(before.paletteEntries(), after.paletteEntries());
			assertArrayEquals(before.storage().map(LongStream::toArray).orElse(null),
					after.storage().map(LongStream::toArray).orElse(null));
		}
	}
}
