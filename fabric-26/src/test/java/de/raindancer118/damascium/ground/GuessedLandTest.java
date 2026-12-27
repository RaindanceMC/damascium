package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.junit.jupiter.api.Test;

class GuessedLandTest {
	@Test
	void theGroundIsNearlyWhereItWillBe() {
		assertIsNear(Planet.of(WorldPresets.NORMAL, 7), 2);
		assertIsNear(Planet.of(WorldPresets.NORMAL, -31), 2);
		// Overhangs everywhere, and nobody can say which one is the ground
		assertIsNear(Planet.of(WorldPresets.AMPLIFIED, 3), 6);
	}

	private static void assertIsNear(Planet planet, double most) {
		var land = planet.land();
		var random = new Random(5);
		double sum = 0;
		int far = 0;
		int count = 400;
		for (int i = 0; i < count; i++) {
			int x = random.nextInt(60000) - 30000;
			int z = random.nextInt(60000) - 30000;
			int off = Math.abs(land.height(x, z) - planet.height(x, z));
			sum += off;
			far += off > 8 ? 1 : 0;
		}
		assertTrue(sum / count < most && far < count / 8, sum / count + " blocks off, " + far + " far off");
	}

	@Test
	void theBiomeIsTheSame() {
		var planet = Planet.of(WorldPresets.NORMAL, 7);
		var land = planet.land();
		var random = new Random(6);
		for (int i = 0; i < 500; i++) {
			int x = random.nextInt(60000) - 30000;
			int z = random.nextInt(60000) - 30000;
			int y = random.nextInt(200) - 40;
			assertEquals(planet.biome(x, y, z), land.biome(x, y, z));
		}
	}
}
