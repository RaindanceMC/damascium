package de.raindancer118.damascium.ground;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import jdk.jfr.Recording;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** How long a chunk takes, step by step, on one thread at a time: -Dground.time=<file for the profile>. */
@EnabledIfSystemProperty(named = "ground.time", matches = ".+")
class PlanetTimeTest {
	private static final String[] STEPS = {"biomes", "stone", "surface"};

	@Test
	void measure() throws Exception {
		var planet = Planet.overworld(118);
		run("warm", planet, 0, 200, 37, 41);
		try (var profile = new Recording()) {
			profile.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
			profile.start();
			for (int round = 0; round < 3; round++) {
				run("far apart", planet, 1000 + 100 * round, 200, 37, 41);
				run("side by side", planet, 5000 + 100 * round, 200, 1, 1);
			}
			profile.stop();
			profile.dump(Path.of(System.getProperty("ground.time")));
		}
	}

	private static void run(String name, Planet planet, int from, int count, int stepX, int stepZ) {
		var times = new long[3][count];
		for (int i = 0; i < count; i++) {
			var chunk = planet.empty(from + i % 20 * stepX, from + i / 20 * stepZ);
			var around = planet.around(chunk);
			long start = System.nanoTime();
			planet.addBiomes(chunk);
			long second = System.nanoTime();
			planet.addStone(chunk);
			long third = System.nanoTime();
			planet.addSurface(chunk, around);
			times[0][i] = second - start;
			times[1][i] = third - second;
			times[2][i] = System.nanoTime() - third;
		}
		var line = new StringBuilder("GROUND ").append(name).append(", ms per chunk, half of them and the fastest tenth below:");
		for (int step = 0; step < 3; step++) {
			Arrays.sort(times[step]);
			line.append(
					String.format(Locale.ROOT, " %s %.2f %.2f", STEPS[step], times[step][count / 2] / 1e6, times[step][count / 10] / 1e6));
		}
		System.out.println(line);
	}
}
