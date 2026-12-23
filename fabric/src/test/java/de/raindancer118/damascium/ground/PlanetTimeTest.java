package de.raindancer118.damascium.ground;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import jdk.jfr.Recording;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** How long a chunk takes, step by step, on one thread at a time: -Dground.time=<file for the profile>. */
@EnabledIfSystemProperty(named = "ground.time", matches = ".+")
class PlanetTimeTest {
	@Test
	void measure() throws Exception {
		var planet = Planet.overworld(118);
		run(planet, 0, 200);
		try (var profile = new Recording()) {
			profile.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
			profile.start();
			for (int round = 0; round < 4; round++) {
				run(planet, 1000 + 100 * round, 200);
			}
			profile.stop();
			profile.dump(Path.of(System.getProperty("ground.time")));
		}
	}

	private static void run(Planet planet, int from, int count) {
		long biomes = 0;
		long stone = 0;
		long surface = 0;
		for (int i = 0; i < count; i++) {
			// Far apart, for many landscapes
			var chunk = planet.empty(from + i % 20 * 37, from + i / 20 * 41);
			var around = planet.around(chunk);
			long start = System.nanoTime();
			planet.addBiomes(chunk);
			long second = System.nanoTime();
			planet.addStone(chunk);
			long third = System.nanoTime();
			planet.addSurface(chunk, around);
			biomes += second - start;
			stone += third - second;
			surface += System.nanoTime() - third;
		}
		System.out.printf(Locale.ROOT, "GROUND biomes %.3f ms, stone %.3f ms, surface %.3f ms per chunk%n", biomes / 1e6 / count, stone / 1e6 / count, surface / 1e6 / count);
	}
}
