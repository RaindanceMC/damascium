package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.BiomeManager;
import org.junit.jupiter.api.Test;

class ZoomTest {
	@Test
	void picksTheSameCellAsMinecraft() {
		var random = new Random(4);
		var zoom = new Zoom(10, 6);
		int[] asked = new int[3];
		for (int world = 0; world < 50; world++) {
			long seed = random.nextLong();
			var minecraft = new BiomeManager((x, y, z) -> {
				asked[0] = x;
				asked[1] = y;
				asked[2] = z;
				return null;
			}, seed);
			int x = random.nextInt(2_000_000) - 1_000_000;
			int y = random.nextInt(300) - 64;
			int z = random.nextInt(2_000_000) - 1_000_000;
			zoom.open(seed, x - 2 >> 2, y - 2 >> 2, z - 2 >> 2);
			for (int i = 0; i < 2000; i++) {
				var pos = new BlockPos(x + random.nextInt(30), y + random.nextInt(16), z + random.nextInt(30));
				minecraft.getBiome(pos);
				int cell = zoom.cell(pos.getX(), pos.getY(), pos.getZ());
				assertArrayEquals(asked, new int[]{(x - 2 >> 2) + cell % 10, (y - 2 >> 2) + cell / 100, (z - 2 >> 2) + cell / 10 % 10}, pos::toShortString);
			}
		}
	}
}
