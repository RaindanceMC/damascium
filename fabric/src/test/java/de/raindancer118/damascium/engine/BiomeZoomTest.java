package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.BiomeManager;
import org.junit.jupiter.api.Test;

class BiomeZoomTest {
	@Test
	void picksTheSameCellAsMinecraft() {
		var random = new Random(4);
		var zoom = new BiomeZoom(10, 6);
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
			int[] found = new int[16];
			for (int i = 0; i < 200; i++) {
				int cellX = random.nextInt(8);
				int cellY = random.nextInt(5);
				int cellZ = random.nextInt(8);
				int height = random.nextInt(4);
				zoom.square((cellY * 10 + cellZ) * 10 + cellX, height, found);
				for (int block = 0; block < 16; block++) {
					var pos = new BlockPos(((x - 2 >> 2) + cellX << 2) + 2 + (block & 3), ((y - 2 >> 2) + cellY << 2) + 2 + height,
							((z - 2 >> 2) + cellZ << 2) + 2 + (block >> 2));
					minecraft.getBiome(pos);
					int cell = found[block];
					assertArrayEquals(asked, new int[] {(x - 2 >> 2) + cell % 10, (y - 2 >> 2) + cell / 100, (z - 2 >> 2) + cell / 10 % 10},
							pos::toShortString);
				}
			}
		}
	}
}
