package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import org.junit.jupiter.api.Test;

class BiomeTintTest {
	/** Minecraft adds up the colours around each block and divides by their number, dropping the rest and the highest byte. */
	@Test
	void blendsLikeTheAverageOfAllAround() {
		var random = new Random(7);
		for (int round = 0; round < 200; round++) {
			int radius = 1 + round % 7;
			int width = 16 + 2 * radius;
			int[] raw = new int[width * width];
			for (int i = 0; i < raw.length; i++) {
				raw[i] = switch (round % 3) {
					case 0 -> random.nextInt();
					case 1 -> -1 - random.nextInt(2);
					default -> random.nextBoolean() ? 0xFFFFFFFF : 0;
				};
			}
			int[] blended = new int[512];
			BiomeTint.blend(raw, radius, blended, 256, new long[width * 16]);
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					int red = 0;
					int green = 0;
					int blue = 0;
					for (int besideZ = z; besideZ <= z + 2 * radius; besideZ++) {
						for (int besideX = x; besideX <= x + 2 * radius; besideX++) {
							int color = raw[besideZ * width + besideX];
							red += color >> 16 & 255;
							green += color >> 8 & 255;
							blue += color & 255;
						}
					}
					int count = (2 * radius + 1) * (2 * radius + 1);
					assertEquals(red / count << 16 | green / count << 8 | blue / count, blended[256 + z * 16 + x], "radius " + radius);
				}
			}
		}
	}

	/** The divisions are done by multiplying, for every sum there can be. */
	@Test
	void dividesExactly() {
		for (int radius = 1; radius <= 7; radius++) {
			int count = (2 * radius + 1) * (2 * radius + 1);
			for (int sum = 0; sum <= 255 * count; sum++) {
				assertEquals(sum / count, (int) (sum * BiomeTint.part(count) >>> 24));
			}
		}
	}
}
