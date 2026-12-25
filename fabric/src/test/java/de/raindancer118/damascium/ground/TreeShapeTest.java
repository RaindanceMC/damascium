package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class TreeShapeTest {
	@Test
	void coarseCellsHaveWhatAnyOfTheirBlocksHas() {
		var random = new Random(3);
		var builder = new TreeShape.Builder();
		builder.log(0, 0, 0);
		for (int i = 0; i < 40; i++) {
			builder.leaf(random.nextInt(-6, 7), random.nextInt(2, 20), random.nextInt(-6, 7));
		}
		var shape = builder.build();
		for (int level = 1; level <= TreeShape.COARSEST; level++) {
			int cell = 1 << level;
			for (int z = -12; z <= 9; z++) {
				for (int x = -12; x <= 9; x++) {
					int top = 0;
					int bottom = Integer.MAX_VALUE;
					for (int i = 0; i < cell * cell; i++) {
						int inX = x + i % cell;
						int inZ = z + i / cell;
						if (shape.top(0, inX, inZ) > 0) {
							top = Math.max(top, shape.top(0, inX, inZ));
							bottom = Math.min(bottom, shape.bottom(0, inX, inZ));
						}
					}
					assertEquals(top, shape.top(level, x, z));
					if (top > 0) {
						assertEquals(bottom, shape.bottom(level, x, z));
					}
				}
			}
		}
	}

	@Test
	void whatIsTooFarAwayIsCutOff() {
		var shape = new TreeShape.Builder().leaf(0, 4, 0).leaf(TreeShape.REACH + 1, 4, 0).leaf(0, 4, -40).build();
		assertEquals(5, shape.height());
		assertEquals(0, shape.top(0, TreeShape.REACH + 1, 0));
		assertEquals(0, shape.top(0, 0, -40));
		assertFalse(shape.hasTrunk(0, 0, 0));
	}

	@Test
	void theTrunkIsWhereItTouchesTheGround() {
		var shape = new TreeShape.Builder().log(0, 0, 0).log(1, 0, 0).log(3, 5, 0).leaf(0, 6, 0).build();
		assertTrue(shape.hasTrunk(0, 0, 0) && shape.hasTrunk(0, 1, 0));
		assertFalse(shape.hasTrunk(0, 3, 0));
		assertTrue(shape.hasTrunk(2, -3, -3));
	}
}
