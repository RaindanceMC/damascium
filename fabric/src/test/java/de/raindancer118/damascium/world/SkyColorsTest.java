package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.util.CubicSampler;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class SkyColorsTest {
	@Test
	void mixesTheSameColors() {
		Chunks.HEIGHT.getHeight();
		List<Holder<Biome>> kinds = VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements()
				.<Holder<Biome>>map(biome -> biome).toList();
		var random = new Random(12);
		for (int round = 0; round < 50; round++) {
			Map<Long, Integer> chunks = new HashMap<>();
			int variety = 1 + random.nextInt(4);
			int[] looks = {0};
			var source = new BiomeManager((x, y, z) -> {
				looks[0]++;
				var chunk = chunks.get(ChunkPos.asLong(x >> 2, z >> 2));
				return chunk == null ? kinds.get(0)
						: kinds.get(
								Math.floorMod(chunk * 31 + (x >> 1) * variety + (z >> 1) + (y >> 2), Math.min(kinds.size(), variety * 9)));
			}, 0);
			CubicSampler.Vec3Fetcher sky = (x, y, z) -> Vec3.fromRGB24(source.getNoiseBiomeAtQuart(x, y, z).value().getSkyColor());
			CubicSampler.Vec3Fetcher fog = (x, y, z) -> Vec3.fromRGB24(source.getNoiseBiomeAtQuart(x, y, z).value().getFogColor())
					.scale(0.3);
			var haze = new SkyColors(true);
			var deaf = new SkyColors(false);
			var at = new Vec3(random.nextDouble() * 20 - 10, random.nextDouble() * 20, random.nextDouble() * 20 - 10);
			int asked = 0;
			for (int frame = 0; frame < 400; frame++) {
				if (random.nextInt(6) == 0) {
					int x = random.nextInt(11) - 5, z = random.nextInt(11) - 5;
					if (random.nextInt(3) == 0) {
						chunks.remove(ChunkPos.asLong(x, z));
					} else {
						chunks.put(ChunkPos.asLong(x, z), random.nextInt(1000));
					}
					haze.invalidateChunk(x, z);
				}
				at = at.add(random.nextGaussian() * 0.1, random.nextGaussian() * 0.05, random.nextGaussian() * 0.1);
				assertEquals(CubicSampler.gaussianSampleVec3(at, sky), deaf.mix(at, sky, source));
				looks[0] = 0;
				var sampled = haze.mix(at, sky, source);
				var fogged = haze.mix(at, fog, source);
				asked += looks[0];
				assertEquals(CubicSampler.gaussianSampleVec3(at, sky), sampled);
				assertEquals(CubicSampler.gaussianSampleVec3(at, fog), fogged);
			}
			assertTrue(asked < 400 * 216, "asked " + asked + " times");
		}
	}

	@Test
	void remembersNoRainIfNobodySpeaks() {
		assertNull(new SkyColors(false).rainBiomes());
	}
}
