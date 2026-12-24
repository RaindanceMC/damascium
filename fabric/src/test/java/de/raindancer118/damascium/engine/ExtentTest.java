package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class ExtentTest {
	/** Lemma 39: nothing in any of the sections is further away. */
	@Test
	void nothingIsFartherAway() {
		var random = new Random(39);
		var extent = new Extent();
		for (int round = 0; round < 2000; round++) {
			extent.clear();
			assertEquals(0, extent.farthest(Vec3.ZERO));
			var camera = new Vec3(random.nextDouble() * 400 - 200, random.nextDouble() * 400 - 200, random.nextDouble() * 400 - 200);
			double farthest = 0;
			for (int i = random.nextInt(20); i >= 0; i--) {
				int x = 16 * (random.nextInt(25) - 12);
				int y = 16 * (random.nextInt(25) - 12);
				int z = 16 * (random.nextInt(25) - 12);
				extent.add(x, y, z);
				for (int corner = 0; corner < 8; corner++) {
					farthest = Math.max(farthest, camera.distanceTo(new Vec3(x + ((corner & 1) == 0 ? -8 : 24),
							y + ((corner & 2) == 0 ? -8 : 24), z + ((corner & 4) == 0 ? -8 : 24))));
				}
			}
			assertTrue(extent.farthest(camera) >= farthest - 1E-9);
		}
	}

	@Test
	void oneSectionIsMeasuredExactly() {
		var extent = new Extent();
		extent.add(16, 32, -48);
		assertEquals(Math.sqrt(3 * 16 * 16), extent.farthest(new Vec3(24, 40, -40)), 1E-9);
	}
}
