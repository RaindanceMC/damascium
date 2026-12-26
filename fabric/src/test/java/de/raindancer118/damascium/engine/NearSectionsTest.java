package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.server.level.ChunkTrackingView;
import org.junit.jupiter.api.Test;

class NearSectionsTest {
	private static final int SIDE = 5;
	private static final int HEIGHT = 7;

	private final Random random = new Random(1);
	private final boolean[] expected = new boolean[SIDE * SIDE * HEIGHT];
	private final NearSections near = new NearSections(-3, -4, 8, SIDE, HEIGHT);

	NearSectionsTest() {
		for (int i = 0; i < expected.length; i++) {
			expected[i] = random.nextBoolean();
			if (expected[i]) {
				near.add(i % SIDE - 3, i / SIDE / SIDE - 4, i / SIDE % SIDE + 8);
			}
		}
	}

	private boolean isExpected(int x, int y, int z) {
		boolean isInside = x >= -3 && x < 2 && y >= -4 && y < 3 && z >= 8 && z < 13;
		return isInside && expected[((y + 4) * SIDE + z - 8) * SIDE + x + 3];
	}

	@Test
	void aBoxIsInItIfAllOfItsSectionsAre() {
		int found = 0;
		for (int i = 0; i < 5000; i++) {
			int x = random.nextInt(8) - 5;
			int y = random.nextInt(10) - 6;
			int z = random.nextInt(8) + 6;
			int size = random.nextInt(2);
			boolean areAll = isExpected(x, y, z) && isExpected(x + size, y, z) && isExpected(x, y + size, z)
					&& isExpected(x + size, y + size, z) && isExpected(x, y, z + 1) && isExpected(x + size, y, z + 1)
					&& isExpected(x, y + size, z + 1) && isExpected(x + size, y + size, z + 1);
			assertEquals(areAll, near.containsAll(x, y, z, x + size, y + size, z + 1));
			found += areAll ? 1 : 0;
		}
		assertTrue(found > 100, "only " + found);
	}

	@Test
	void surroundsAPlaceWithoutLookingBeyondTheWorld() {
		var all = new NearSections(-3, -4, 8, SIDE, HEIGHT);
		for (int i = 0; i < expected.length; i++) {
			all.add(i % SIDE - 3, i / SIDE / SIDE - 4, i / SIDE % SIDE + 8);
		}
		assertTrue(all.surrounds(-1, 0, 10, 2));
		assertFalse(all.surrounds(0, 0, 10, 2), "one row is missing");
		assertTrue(all.surrounds(-1, 9, 10, 2), "there is nothing above the world");
		assertTrue(all.surrounds(-1, -9, 10, 2));
		assertFalse(near.surrounds(-1, 0, 10, 2));
		assertFalse(NearSections.NONE.surrounds(0, 0, 0, 1));
	}

	@Test
	void hasWhatWasAddedAndNothingOutside() {
		for (int i = 0; i < 20 * 20 * 20; i++) {
			int x = i % 20 - 10;
			int y = i / 20 % 20 - 10;
			int z = i / 400;
			assertEquals(isExpected(x, y, z), near.contains(x, y, z));
			boolean isClose = (x + 1) * (x + 1) + (z - 10) * (z - 10) <= 4 && Math.abs(y - 1) <= 2;
			assertEquals(isExpected(x, y, z) && isClose, near.within(-1, 1, 10, 2).contains(x, y, z));
		}
	}

	/** Built sections stay for a while after they have left the view, for the case that the player comes back. */
	@Test
	void whatIsNotDrawnIsNotNear() {
		var grid = new Grid(4, 0, 1);
		grid.center(0, 0, (slot, x, z) -> {});
		Arrays.fill(grid.state, Grid.READY);
		grid.center(3, 2, (slot, x, z) -> {});
		var near = NearSections.of(grid, 3, 2);
		int leftBehind = 0;
		for (int slot = 0; slot < grid.slots(); slot++) {
			boolean isReady = grid.state[slot] == Grid.READY;
			boolean isDrawn = isReady && ChunkTrackingView.isInViewDistance(3, 2, 4, grid.x(slot), grid.z(slot));
			assertEquals(isDrawn, near.contains(grid.x(slot), 0, grid.z(slot)));
			leftBehind += isReady && !isDrawn ? 1 : 0;
		}
		assertTrue(leftBehind > 0);
	}

	/** As farBit and farIsSet do it in far.glsl. */
	@Test
	void theShadersFindTheSame() {
		var bytes = ByteBuffer.allocateDirect(near.bytes() + 32).order(ByteOrder.nativeOrder());
		near.write(bytes, 32);
		assertEquals(0, near.bytes() % 16);
		for (int i = 0; i < 20 * 20 * 20; i++) {
			int x = i % 20 - 10;
			int y = i / 20 % 20 - 10;
			int z = i / 400;
			int cellX = x - bytes.getInt(32);
			int cellY = y - bytes.getInt(36);
			int cellZ = z - bytes.getInt(40);
			boolean isInside = cellX >= 0 && cellX < SIDE && cellY >= 0 && cellY < HEIGHT && cellZ >= 0 && cellZ < SIDE;
			int bit = (cellZ * SIDE + cellX) * HEIGHT + cellY;
			int word = isInside ? bytes.getInt(32 + 16 * (1 + (bit >> 7)) + 4 * (bit >> 5 & 3)) : 0;
			assertEquals(isExpected(x, y, z), (word >>> (bit & 31) & 1) != 0);
		}
	}
}
