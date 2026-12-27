package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.server.level.ChunkTrackingView;
import org.junit.jupiter.api.Test;

/** Lemma 13 is about 1.21.1. Since 1.21.11 the server sends the diagonal neighbours as well, so no column in view waits for one in vain. */
class BorderColumnsTest {
	@Test
	void theServerSendsAllNeighbours() {
		for (int distance = 2; distance <= 32; distance++) {
			for (int x = -distance - 1; x <= distance + 1; x++) {
				for (int z = -distance - 1; z <= distance + 1; z++) {
					if (ChunkTrackingView.isInViewDistance(0, 0, distance, x, z)) {
						int column = x;
						int row = z;
						int radius = distance;
						assertTrue(BorderColumns.isComplete(
								i -> ChunkTrackingView.isWithinDistance(0, 0, radius, column + i % 3 - 1, row + i / 3 - 1, true)));
					}
				}
			}
		}
	}
}
