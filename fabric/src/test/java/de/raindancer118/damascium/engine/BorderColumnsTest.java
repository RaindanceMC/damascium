package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.server.level.ChunkTrackingView;
import org.junit.jupiter.api.Test;

/** Lemma 13: which neighbours a column in view can count on. */
class BorderColumnsTest {
	@Test
	void theServerSendsAllDirectNeighboursButNotAllDiagonalOnes() {
		for (int distance = 2; distance <= 32; distance++) {
			int alone = 0;
			for (int x = -distance - 1; x <= distance + 1; x++) {
				for (int z = -distance - 1; z <= distance + 1; z++) {
					if (!ChunkTrackingView.isInViewDistance(0, 0, distance, x, z)) {
						continue;
					}
					var sent = new boolean[9];
					for (int i = 0; i < 9; i++) {
						sent[i] = ChunkTrackingView.isWithinDistance(0, 0, distance, x + i % 3 - 1, z + i / 3 - 1, true);
					}
					assertTrue(BorderColumns.isBuildable(i -> sent[i]), distance + ": " + x + " " + z);
					alone += BorderColumns.isComplete(i -> sent[i]) ? 0 : 1;
				}
			}
			assertTrue(distance < 3 || alone > 0, "distance " + distance);
		}
	}

	@Test
	void onlyDiagonalOnesMayBeMissing() {
		for (int missing = 0; missing < 9; missing++) {
			int gone = missing;
			assertEquals(missing % 2 == 0 && missing != 4, BorderColumns.isBuildable(i -> i != gone));
			assertFalse(BorderColumns.isComplete(i -> i != gone));
		}
	}

	@Test
	void waitsTwoSecondsAndKeepsTheOrder() {
		var edges = new BorderColumns();
		var opened = new StringBuilder();
		edges.add(1, 2, 0);
		edges.add(3, 4, 1_000_000_000);
		edges.open(1_900_000_000, (x, z) -> opened.append(x).append(z).append(' '));
		assertEquals("", opened.toString());
		edges.open(2_500_000_000L, (x, z) -> opened.append(x).append(z).append(' '));
		assertEquals("12 ", opened.toString());
		assertFalse(edges.isEmpty());
		edges.open(3_000_000_000L, (x, z) -> opened.append(x).append(z).append(' '));
		assertEquals("12 34 ", opened.toString());
		assertTrue(edges.isEmpty());
	}
}
