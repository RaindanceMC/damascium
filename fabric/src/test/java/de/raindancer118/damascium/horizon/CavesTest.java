package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** The rules are in docs/proof/horizon.md, 1. */
class CavesTest {
	private static final int SEA = 40;
	private static final int DARK = 0x07;
	private static final int LIT = 0x17;

	private final Caves caves = new Caves(SEA);

	/** @param heights of a single column: where each run ends and begins, from the top */
	private static Columns column(int light, int... heights) {
		var to = new Columns.Writer(1);
		for (int i = 0; i < heights.length; i += 2) {
			to.add(Run.of(heights[i + 1], heights[i], 1 + i, 0, i == 0 ? 0xF0 : light, 0, false));
		}
		to.endColumn(0);
		return to.finish();
	}

	private boolean isClosed(Columns columns, int level, int y) {
		return Cells.run(caves.close(columns, level), 0, y, 0) != 0;
	}

	@Test
	void onlyDarkCavesDeepInTheGroundAreFilledUp() {
		assertTrue(isClosed(column(DARK, 50, 30, 20, 0), 0, 25));
		assertTrue(!isClosed(column(LIT, 50, 30, 20, 0), 0, 25));
		// The one in the mountain ends above the sea, the other one exactly there
		assertTrue(!isClosed(column(DARK, 60, 41, 20, 0), 0, 25));
		assertTrue(isClosed(column(DARK, 60, 40, 20, 0), 0, 25));
	}

	/** Everything below the ceiling of the Nether is dark, and players live there. */
	@Test
	void onlyWorldsWithASkyAndASeaHaveThem() {
		assertEquals(127, Caves.sea(true, false, -64));
		assertEquals(0, Caves.sea(false, false, 0));
		assertEquals(0, Caves.sea(true, true, -64));
		var nether = column(DARK, 50, 30, 20, 0);
		assertEquals(nether, new Caves(Caves.sea(false, false, 0)).close(nether, 0));
	}

	@Test
	void nothingHangsBelowAPlatform() {
		assertTrue(!isClosed(column(DARK, 37, 30, 20, 0), 0, 25));
		assertTrue(isClosed(column(DARK, 38, 30, 20, 0), 0, 25));
		// A tower of platforms, each of them seven blocks thick
		var tower = column(DARK, 39, 32, 27, 20, 15, 8, 3, 0);
		assertEquals(tower, caves.close(tower, 0));
	}

	@Test
	void aCaveBelowAnotherOneCountsItsRock() {
		var both = column(DARK, 60, 38, 30, 28, 20, 0);
		assertTrue(isClosed(both, 0, 32));
		assertTrue(isClosed(both, 0, 25));
	}

	@Test
	void coarseLevelsCountInBlocks() {
		assertTrue(isClosed(column(DARK, 22, 20, 10, 0), 2, 15) == false);
		assertTrue(isClosed(column(DARK, 12, 10, 5, 0), 2, 7));
		assertTrue(!isClosed(column(DARK, 11, 10, 5, 0), 2, 7));
	}

	@Test
	void waterIsNoRoof() {
		var to = new Columns.Writer(1);
		to.add(Run.of(20, 38, Cells.WATER, 0, 0xF0, 0, true));
		to.add(Run.of(0, 10, 1, 0, DARK, 0, false));
		to.endColumn(0);
		var lake = to.finish();
		assertEquals(lake, caves.close(lake, 0));
		assertEquals(10, caves.lowestOpening(lake, 0, 0));
	}

	@Test
	void aLakeInACaveGoesWithIt() {
		var to = new Columns.Writer(1);
		to.add(Run.of(30, 50, 1, 0, 0xF0, 0, false));
		to.add(Run.of(15, 20, Cells.WATER, 0, DARK, 0, true));
		to.add(Run.of(0, 15, 2, 0, 0, 0, false));
		to.endColumn(0);
		var closed = caves.close(to.finish(), 0);
		assertEquals(1, Run.look(Cells.run(closed, 0, 17, 0)));
		assertEquals(2, closed.size());
		assertEquals(50, caves.lowestOpening(closed, 0, 0));
	}

	@Test
	void theSeaOfAWorldWithoutASkyIsNowhere() {
		var cave = column(DARK, 50, 30, 20, 0);
		assertEquals(cave, new Caves(0).close(cave, 0));
	}

	/** What one level fills up, the edges next to it may still have to look into. */
	@Test
	void theLowestOpeningIsNeverAboveOneThatStaysOpen() {
		var random = new Random(8);
		for (int round = 0; round < 200; round++) {
			var tile = Cells.columns(random, 8, 60);
			var closed = caves.close(tile, 0);
			for (int column = 0; column < 64; column++) {
				int lowest = 60;
				for (int y = 59; y >= 0; y--) {
					long run = Cells.run(closed, column % 8, y, column / 8);
					lowest = run == 0 || Run.isClear(run) ? y : lowest;
				}
				assertTrue(caves.lowestOpening(tile, column, 0) <= lowest);
				assertTrue(new Caves(0).lowestOpening(tile, column, 0) <= caves.lowestOpening(tile, column, 0));
			}
		}
	}
}
