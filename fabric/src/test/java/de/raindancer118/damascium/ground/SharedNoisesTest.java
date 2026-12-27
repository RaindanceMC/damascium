package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Random;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import org.junit.jupiter.api.Test;

class SharedNoisesTest {
	private static final int PLACES = 3000;

	@Test
	void theClimateIsTheSame() {
		for (var planet : List.of(Planet.overworld(118), Planet.amplified(3), Planet.nether(5))) {
			var real = planet.random.sampler();
			var shared = SharedNoises.in(real);
			var random = new Random(9);
			int x = 0;
			int y = 0;
			int z = 0;
			for (int i = 0; i < PLACES; i++) {
				// Often only one of them changes, or none
				x = random.nextInt(3) == 0 ? random.nextInt(2_000_000) - 1_000_000 : x;
				y = random.nextInt(3) == 0 ? random.nextInt(96) - 16 : y;
				z = random.nextInt(3) == 0 ? random.nextInt(2_000_000) - 1_000_000 : z;
				assertEquals(real.sample(x, y, z), shared.sample(x, y, z));
			}
		}
	}

	/** That is how strongholds find their place. */
	@Test
	void theSameBiomeIsFound() {
		var planet = Planet.overworld(-4);
		var biomes = planet.generator.getBiomeSource();
		var random = new Random(2);
		for (int i = 0; i < 6; i++) {
			int x = random.nextInt(40_000) - 20_000;
			int z = random.nextInt(40_000) - 20_000;
			var real = search(biomes, x, z, planet.random.sampler());
			assertEquals(real, search(biomes, x, z, SharedNoises.in(planet.random.sampler())));
		}
	}

	private static String search(BiomeSource biomes, int x, int z, Climate.Sampler sampler) {
		var draws = RandomSource.create(77);
		var found = biomes.findBiomeHorizontal(x, 0, z, 112, biome -> biome.is(Biomes.FOREST) || biome.is(Biomes.PLAINS), draws, sampler);
		return found + ", next random number " + draws.nextLong();
	}
}
