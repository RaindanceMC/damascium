package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.Test;

class GuessedLandTest {
	/** Minecraft's own answer for one place, which takes it as long as a part of a chunk. */
	private static int real(Planet planet, int x, int z) {
		return planet.generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, planet.height, planet.random);
	}

	private static GuessedLand land(Planet planet) {
		return new GuessedLand(planet.generator.generatorSettings().value(), planet.random, planet.generator.getBiomeSource());
	}

	@Test
	void theGroundIsNearlyWhereItWillBe() {
		assertIsNear(Planet.overworld(7), 2);
		assertIsNear(Planet.overworld(-31), 2);
		// Overhangs everywhere, and nobody can say which one is the ground
		assertIsNear(Planet.amplified(3), 6);
	}

	private static void assertIsNear(Planet planet, double most) {
		var land = land(planet);
		var random = new Random(5);
		double sum = 0;
		int far = 0;
		int count = 400;
		for (int i = 0; i < count; i++) {
			int x = random.nextInt(60000) - 30000;
			int z = random.nextInt(60000) - 30000;
			int off = Math.abs(land.height(x, z) - real(planet, x, z));
			sum += off;
			far += off > 8 ? 1 : 0;
		}
		assertTrue(sum / count < most && far < count / 8, sum / count + " blocks off, " + far + " far off");
	}

	@Test
	void theBiomeIsTheSame() {
		var planet = Planet.overworld(7);
		var land = land(planet);
		var random = new Random(6);
		for (int i = 0; i < 2000; i++) {
			int x = random.nextInt(60000) - 30000;
			int z = random.nextInt(60000) - 30000;
			int y = random.nextInt(200) - 40;
			assertEquals(planet.generator.getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, planet.random.sampler()),
					land.biome(x, y, z));
		}
	}
}
