package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.server.level.ChunkTrackingView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SharedRingTest {
	private static final int ALL = 0xFFFF;
	private static final int CHUNK = 16;

	private static boolean isDrawn(int chunks, int awayX, int awayZ) {
		return ChunkTrackingView.isInViewDistance(0, 0, chunks, awayX, awayZ);
	}

	/** docs/proof/horizon.md, 6: no pixel ends where the chunks do. */
	@ParameterizedTest
	@ValueSource(ints = {2, 3, 5, 8, 12, 16, 32, 64, 128})
	void endsBeforeTheChunksDo(int chunks) {
		double nearest = Double.MAX_VALUE;
		double farthest = 0;
		for (int z = -chunks - 2; z <= chunks + 2; z++) {
			for (int x = -chunks - 2; x <= chunks + 2; x++) {
				double gapX = Math.max(0, Math.abs(x) - 1) * CHUNK;
				double gapZ = Math.max(0, Math.abs(z) - 1) * CHUNK;
				if (isDrawn(chunks, x, z)) {
					farthest = Math.max(farthest, Math.hypot(gapX + 2 * CHUNK, gapZ + 2 * CHUNK));
				} else {
					nearest = Math.min(nearest, Math.hypot(gapX, gapZ));
				}
			}
		}
		int blocks = chunks * CHUNK;
		assertTrue(SharedRing.lastEnd(blocks) < nearest);
		assertTrue(farthest <= blocks + SharedRing.BEYOND, () -> "too little for " + chunks);
		// Tiles further inside are left out
		assertTrue(SharedRing.firstEnd(blocks) >= blocks - 3 * CHUNK);
		assertTrue(farthestOfInner(SharedRing.nearOnly(chunks)) <= SharedRing.firstEnd(blocks));
	}

	private static double farthestOfInner(int chunks) {
		double farthest = 0;
		for (int x = 0; x <= chunks; x++) {
			int z = (int) Math.sqrt(chunks * chunks - x * x);
			farthest = Math.max(farthest, Math.hypot(x + 1, z + 1) * CHUNK);
		}
		return farthest;
	}

	/** Leaves out one chunk after the other and asks whether that is noticed just where it matters. */
	@ParameterizedTest
	@ValueSource(ints = {2, 8, 20})
	void noticesEveryChunkThatIsMissing(int chunks) {
		var random = new Random(7);
		int playerX = 1000 * 16 + 5;
		int playerZ = -3;
		var ring = new SharedRing();
		for (int round = 0; round < 400; round++) {
			int awayX = random.nextInt(2 * chunks + 7) - chunks - 3;
			int awayZ = random.nextInt(2 * chunks + 7) - chunks - 3;
			ring.ask(playerX, playerZ, chunks);
			tellAll(ring, playerX, playerZ, chunks, playerX + awayX, playerZ + awayZ, round % 3);
			boolean mayBeIn = Math.hypot(Math.abs(awayX) + 1, Math.abs(awayZ) + 1) * CHUNK > SharedRing.firstEnd(chunks * CHUNK);
			boolean matters = isDrawn(chunks, awayX, awayZ) && mayBeIn;
			assertEquals(!matters, ring.isCovered(), awayX + " " + awayZ);
		}
	}

	/** Tells about the tiles of one level around the player, without the piece that this chunk is in. */
	private static void tellAll(SharedRing ring, int playerX, int playerZ, int chunks, int missingX, int missingZ, int level) {
		int size = 4 << level;
		int cell = 1 << level;
		for (int z = Math.floorDiv(playerZ - chunks - 9, size); z <= Math.floorDiv(playerZ + chunks + 9, size); z++) {
			for (int x = Math.floorDiv(playerX - chunks - 9, size); x <= Math.floorDiv(playerX + chunks + 9, size); x++) {
				boolean isIn = Math.floorDiv(missingX, size) == x && Math.floorDiv(missingZ, size) == z;
				int left = Math.floorMod(missingZ, size) / cell * 4 + Math.floorMod(missingX, size) / cell;
				ring.tell(TileKey.of(level, x, z), isIn && level == 0 ? ALL & ~(1 << left) : ALL);
				if (isIn && level > 0) {
					// Finer ones know the rest of that piece
					ring.ask(playerX, playerZ, chunks);
				}
			}
		}
		if (level > 0) {
			tellAll(ring, playerX, playerZ, chunks, missingX, missingZ, 0);
		}
	}

	@Test
	void comesSlowlyAndGoesFast() {
		var ring = new SharedRing();
		ring.ask(0, 0, 8);
		assertFalse(ring.isShown());
		ring.move(true, 100_000_000);
		assertTrue(ring.isShown());
		double first = ring.end();
		assertTrue(first > SharedRing.lastEnd(8 * CHUNK));
		for (int i = 0; i < 20; i++) {
			ring.move(true, 100_000_000);
			assertTrue(ring.end() <= first);
			first = ring.end();
		}
		assertEquals(SharedRing.lastEnd(8 * CHUNK), first);
		for (int i = 0; i < 3; i++) {
			ring.move(false, 100_000_000);
		}
		assertFalse(ring.isShown());
	}
}
