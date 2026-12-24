package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import org.junit.jupiter.api.Test;

class SkyDepthTest {
	@Test
	void findsWhatMinecraftFinds() {
		var random = new Random(1);
		int floor = Chunks.HEIGHT.getMinBuildHeight() - 1;
		int inside = 0;
		for (int round = 0; round < 600; round++) {
			var chunk = Chunks.random(random, 0, 0, round % 4 == 0 ? 0 : .9 + random.nextDouble() * .1);
			var expected = new ChunkSkyLightSources(Chunks.HEIGHT);
			expected.fillFrom(chunk);
			var depths = SkyDepth.compute(chunk, floor);
			for (int column = 0; column < 256; column++) {
				int depth = depths[column] == floor ? ChunkSkyLightSources.NEGATIVE_INFINITY : depths[column];
				assertEquals(expected.getLowestSourceY(column & 15, column >> 4), depth, "column " + column + " in round " + round);
				if (depth > floor && depth < 64) {
					inside++;
				}
			}
		}
		assertEquals(true, inside > 50_000, "most columns should end somewhere in the middle, not " + inside);
	}
}
