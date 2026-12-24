package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SurroundingBlocksTest {
	/** What the end of Entity.move leaves behind. */
	private record Left(int ticks, boolean hisses) {}

	private static Left end(boolean nothingBurns, boolean wasOnFire, int ticks, int best, boolean wet) {
		if (!nothingBurns) {
			return new Left(ticks, false);
		}
		return new Left(ticks <= 0 ? -best : ticks, wasOnFire && wet);
	}

	@Test
	void asksForFireWheneverItMatters() {
		int asked = 0, all = 0;
		for (int best : new int[] {0, 1, 20}) {
			for (int ticks = -25; ticks <= 25; ticks++) {
				for (int i = 0; i < 4; i++) {
					boolean wasOnFire = (i & 1) != 0, wet = (i & 2) != 0;
					boolean asks = SurroundingBlocks.needsFireCheck(wasOnFire, ticks, best);
					if (!asks) {
						assertEquals(end(true, wasOnFire, ticks, best, wet), end(false, wasOnFire, ticks, best, wet));
					}
					asked += asks ? 1 : 0;
					all++;
				}
			}
			assertEquals(false, SurroundingBlocks.needsFireCheck(false, -best, best));
		}
		assertTrue(asked < all, "always asks");
	}
}
