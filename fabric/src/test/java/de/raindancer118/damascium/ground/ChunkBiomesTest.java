package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ChunkBiomesTest {
	private static final LevelHeightAccessor HEIGHTS = LevelHeightAccessor.create(-64, 384);

	/** From 1.21.11 on even the place of a chunk needs it. */
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Biomes of all sizes, down to those that end at every corner. */
	@Test
	void findsTheBiomesOfMinecraft() {
		@SuppressWarnings("unchecked")
		Holder<Biome>[] biomes = Stream.generate(() -> Holder.direct((Biome) null)).limit(5).toArray(Holder[]::new);
		var random = new Random(11);
		for (int round = 0; round < 24; round++) {
			int size = 1 << round % 6;
			long salt = random.nextLong();
			var asked = new int[1];
			BiomeManager.NoiseBiomeSource source = (x, y, z) -> {
				asked[0]++;
				long place = (Math.floorDiv(x, size) * 73856093L ^ Math.floorDiv(y, size) * 19349663L ^ Math.floorDiv(z, size) * 83492791L)
						* 0x9E3779B97F4A7C15L + salt;
				return biomes[(int) Long.remainderUnsigned(place ^ place >>> 31, biomes.length)];
			};
			long seed = random.nextLong();
			var minecraft = new BiomeManager(source, seed);
			var chunk = new ChunkPos(random.nextInt(2001) - 1000, random.nextInt(2001) - 1000);
			var zones = new ChunkBiomes(source, seed, chunk, HEIGHTS);
			int blocks = 0, ours = 0;
			for (int y = HEIGHTS.getMinBuildHeight() - 6; y <= HEIGHTS.getMaxBuildHeight() + 6; y++) {
				for (int i = 0; i < 400; i++) {
					// Two blocks around the chunk as well
					var pos = new BlockPos(chunk.getMinBlockX() - 2 + i % 20, y, chunk.getMinBlockZ() - 2 + i / 20);
					var expected = minecraft.getBiome(pos);
					int before = asked[0];
					assertSame(expected, zones.getBiome(pos), () -> pos + " with biomes of " + size);
					ours += asked[0] - before;
					blocks++;
				}
			}
			if (size >= 16) {
				assertTrue(ours < blocks / 2, "asked for " + ours + " biomes at " + blocks + " blocks");
			}
		}
	}
}
