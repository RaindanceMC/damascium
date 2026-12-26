package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class TileMeshesTest {
	private static final long SECOND = 1_000_000_000L;
	private static final long TILE = TileKey.of(0, 1, 2);

	private final TileMeshes meshes = new TileMeshes(null);

	/** Tiles are only looked for again after a few steps, or not at all while the computer sleeps. */
	@Test
	void keepsWhatIsDrawnForAPlayerWhoStandsStill() {
		var entry = meshes.use(TILE, SECOND);
		meshes.tidy(1000 * SECOND, SECOND, tile -> false);
		assertSame(entry, meshes.use(TILE, 1000 * SECOND));
	}

	@Test
	void letsGoOfWhatNobodyHasAskedForInAWhile() {
		var entry = meshes.use(TILE, SECOND);
		meshes.tidy(10 * SECOND, 9 * SECOND, tile -> false);
		assertSame(entry, meshes.use(TILE, SECOND));
		meshes.tidy(100 * SECOND, 99 * SECOND, tile -> false);
		assertNotSame(entry, meshes.use(TILE, 100 * SECOND));
	}

	/** After a jump the graphics card would have to hold two landscapes. */
	@Test
	void whatIsFarAwayGoesAtOnce() {
		var entry = meshes.use(TILE, SECOND);
		meshes.tidy(2 * SECOND, SECOND, tile -> true);
		assertSame(entry, meshes.use(TILE, SECOND), "it is drawn");
		meshes.tidy(3 * SECOND, 2 * SECOND, tile -> tile != TILE);
		assertSame(entry, meshes.use(TILE, SECOND));
		meshes.tidy(3 * SECOND, 2 * SECOND, tile -> tile == TILE);
		assertNotSame(entry, meshes.use(TILE, 3 * SECOND));
	}
}
