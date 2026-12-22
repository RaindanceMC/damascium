package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class SmallPositionsTest {
	@Test
	void everyPositionIsTheOneAskedFor() {
		for (int x = -3; x < 50; x++) {
			for (int y = -3; y < 50; y++) {
				for (int z = -3; z < 50; z++) {
					assertEquals(new BlockPos(x, y, z), SmallPositions.of(x, y, z));
				}
			}
		}
		assertEquals(new BlockPos(Integer.MIN_VALUE, 0, Integer.MAX_VALUE), SmallPositions.of(Integer.MIN_VALUE, 0, Integer.MAX_VALUE));
	}

	@Test
	void sameCornerOfABuildingSameObject() {
		assertSame(SmallPositions.of(31, 0, 7), SmallPositions.of(31, 0, 7));
	}
}
