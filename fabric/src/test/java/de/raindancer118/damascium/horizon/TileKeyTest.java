package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class TileKeyTest {
	private static final int FARTHEST = 30_000_000;

	private final Random random = new Random(5);

	@Test
	void whatGoesInComesOut() {
		for (int round = 0; round < 10_000; round++) {
			int level = random.nextInt(TileKey.HIGHEST_LEVEL + 1);
			int x = random.nextInt(-FARTHEST, FARTHEST) >> 6 + level;
			int z = random.nextInt(-FARTHEST, FARTHEST) >> 6 + level;
			long tile = TileKey.of(level, x, z);
			assertEquals(level, TileKey.level(tile));
			assertEquals(x, TileKey.x(tile));
			assertEquals(z, TileKey.z(tile));
		}
	}

	@Test
	void theFourChildrenBelongToTheirParentAndCoverIt() {
		for (int round = 0; round < 1000; round++) {
			int x = random.nextInt(-FARTHEST, FARTHEST);
			int z = random.nextInt(-FARTHEST, FARTHEST);
			int level = 1 + random.nextInt(TileKey.HIGHEST_LEVEL);
			long tile = TileKey.at(level, x, z);
			int owners = 0;
			for (int i = 0; i < 4; i++) {
				assertEquals(tile, TileKey.parent(TileKey.child(tile, i)));
				owners += TileKey.child(tile, i) == TileKey.at(level - 1, x, z) ? 1 : 0;
			}
			assertEquals(1, owners);
		}
	}

	@Test
	void noBlockOfATileIsNearerThanTheTile() {
		for (int round = 0; round < 10_000; round++) {
			int x = random.nextInt(-5000, 5000);
			int z = random.nextInt(-5000, 5000);
			long tile = TileKey.at(random.nextInt(5), x, z);
			double fromX = random.nextDouble(-5000, 5000);
			double fromZ = random.nextDouble(-5000, 5000);
			assertTrue(TileKey.distance(tile, fromX, fromZ) <= Math.hypot(x + 0.5 - fromX, z + 0.5 - fromZ));
			assertEquals(0, TileKey.distance(tile, x + 0.5, z + 0.5));
		}
	}
}
