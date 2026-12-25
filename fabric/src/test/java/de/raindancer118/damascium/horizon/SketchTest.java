package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.ground.Trees;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SketchTest {
	private static final int SEA = 63;
	private static final int TOP = 1;
	private static final int ROCK = 2;
	private static final int LEAVES = 3;
	private static final int ICE = 4;
	private static final int LOG = 5;
	private static final int SOIL = 20;
	private static final int BED = 21;
	private static final int BIOME = 12;
	private static final Cells MEANING = new Cells(1, 1);

	/** A slope that rises by one block for every eight to the east, with the sea west of it. */
	private static int height(int x) {
		return Math.clamp(SEA + Math.floorDiv(x, 8), 1, 200);
	}

	private static Sketch sketch(float trees, boolean isSnowy) {
		var ground = new Sketch.Ground(BIOME, TOP, SOIL, ROCK, BED,
				List.of(new Sketch.Tree(LOG, LEAVES, trees, List.of(Trees.round(3, 7)))));
		return new Sketch(new Sketch.World(() -> (x, z) -> Sketch.place(height(x), isSnowy, 0), number -> ground, Cells.WATER, Cells.SNOW,
				ICE, SEA), Runnable::run);
	}

	private static Columns whole(Sketch sketch, long tile) {
		assertNull(sketch.prepare(tile));
		return sketch.fill(tile, null, MEANING);
	}

	/** @return the top of the ground, in cells */
	private static int ground(Columns columns, int x, int z) {
		int column = z * TileKey.SIDE + x;
		for (int i = columns.first(column); i < columns.end(column); i++) {
			int look = Run.look(columns.run(i));
			if (look == TOP || look == SOIL || look == BED) {
				return Run.top(columns.run(i));
			}
		}
		return 0;
	}

	@Test
	void theGroundIsWhereTheLandSays() {
		for (int level = 0; level <= TileKey.HIGHEST_LEVEL; level++) {
			var sketch = sketch(0, false);
			for (int tileX = -1; tileX <= 1; tileX++) {
				var columns = whole(sketch, TileKey.of(level, tileX, 3));
				for (int x = 0; x < TileKey.SIDE; x++) {
					int middle = ((tileX * TileKey.SIDE + x) << level) + (1 << level) / 2;
					// Half a block from rounding, one from the steps between the places
					assertEquals(height(middle), ground(columns, x, 9) << level, (1 << level) + 1.5, "level " + level + " at " + middle);
				}
			}
		}
	}

	@Test
	void theSeaIsAsHighAsTheRealOne() {
		// Farther away its floor is in the same cell, and that hides it as in real tiles
		for (int level = 0; 1 << level < SEA; level++) {
			var columns = whole(sketch(0, false), TileKey.of(level, -1, 0));
			long water = columns.run(columns.first(0));
			assertEquals(Cells.WATER, Run.look(water));
			assertTrue(Run.isClear(water));
			int surface = (Run.top(water) << level) - Run.drop(water) * Run.dropStep(level);
			assertTrue(surface >= SEA && surface < SEA + Run.dropStep(level), "level " + level + ": " + surface);
		}
	}

	@Test
	void theGroundHasLayers() {
		int inland = 40;
		var land = whole(sketch(0, false), TileKey.of(0, 0, 0));
		assertEquals(height(inland), ground(land, inland, 0));
		assertEquals(List.of(TOP, 1, SOIL, 3, ROCK, height(inland) - 4), layers(land, inland));
		// Grass needs light, and far down there is no soil either
		var sea = whole(sketch(0, false), TileKey.of(0, -1, 0));
		assertEquals(List.of(Cells.WATER, 2, SOIL, 4, ROCK, SEA - 6), layers(sea, TileKey.SIDE - 16));
		var deep = whole(sketch(0, false), TileKey.of(0, -2, 0));
		assertEquals(List.of(Cells.WATER, 12, BED, 4, ROCK, SEA - 16), layers(deep, TileKey.SIDE - 32));
	}

	/** @return the look and the height of each run, from the top down */
	private static List<Integer> layers(Columns columns, int column) {
		var layers = new ArrayList<Integer>();
		for (int i = columns.first(column); i < columns.end(column); i++) {
			layers.add(Run.look(columns.run(i)));
			layers.add(Run.top(columns.run(i)) - Run.bottom(columns.run(i)));
		}
		return layers;
	}

	@Test
	void whatIsKnownStays() {
		var tile = TileKey.of(0, 5, -7);
		var part = Cells.columns(new Random(4), 16, 30);
		var known = Cells.with(Columns.unknown(TileKey.SIDE), 16, 32, part);
		var filled = whole(sketch(0.5F, false), tile);
		var both = sketch(0.5F, false).fill(tile, known, MEANING);
		assertEquals(Cells.with(filled, 16, 32, part), both);
		assertTrue(Sketch.isComplete(both));
		assertSame(both, sketch(0.5F, false).fill(tile, both, MEANING));
	}

	/** Runs may not overlap or be empty, or else there are faces inside of others. */
	@Test
	void runsLieOnTopOfEachOther() {
		for (int level = 0; level <= TileKey.HIGHEST_LEVEL; level++) {
			for (boolean isSnowy : new boolean[] {false, true}) {
				for (int tileX = -1; tileX <= 0; tileX++) {
					var columns = whole(sketch(0.4F, isSnowy), TileKey.of(level, tileX, 0));
					for (int column = 0; column < TileKey.SIDE * TileKey.SIDE; column++) {
						int above = Run.MOST_HEIGHT;
						for (int i = columns.first(column); i < columns.end(column); i++) {
							long run = columns.run(i);
							assertTrue(Run.bottom(run) < Run.top(run) && Run.top(run) <= above, "level " + level);
							above = Run.bottom(run);
						}
						assertEquals(0, above);
						assertEquals(BIOME, columns.biome(column));
					}
				}
			}
		}
	}

	@Test
	void treesAreTheSameWhereTilesMeet() {
		// Seen from far above, a quarter of a coarse tile has its trees where the finer one has them
		var fine = whole(sketch(0.6F, false), TileKey.of(0, 5, 0));
		var coarse = whole(sketch(0.6F, false), TileKey.of(1, 2, 0));
		int trees = 0;
		int missing = 0;
		for (int column = 0; column < TileKey.SIDE * TileKey.SIDE; column++) {
			if (hasLeaves(fine, column)) {
				trees++;
				int x = TileKey.SIDE / 2 + column % TileKey.SIDE / 2;
				missing += hasLeaves(coarse, column / TileKey.SIDE / 2 * TileKey.SIDE + x) ? 0 : 1;
			}
		}
		// 0.6 trees with 28 blocks each for 36 blocks
		assertEquals(1 - Math.exp(-0.6 * 28 / 36), trees / (double) (TileKey.SIDE * TileKey.SIDE), 0.1);
		assertTrue(missing < trees / 20, missing + " of " + trees);
	}

	private static boolean hasLeaves(Columns columns, int column) {
		return Run.look(columns.run(columns.first(column))) == LEAVES;
	}

	@Test
	void trunksCarryTheLeaves() {
		var columns = whole(sketch(0.6F, false), TileKey.of(0, 5, 0));
		int trunks = 0;
		for (int column = 0; column < TileKey.SIDE * TileKey.SIDE; column++) {
			for (int i = columns.first(column); i < columns.end(column); i++) {
				if (Run.look(columns.run(i)) == LOG) {
					trunks++;
					assertEquals(LEAVES, Run.look(columns.run(i - 1)));
					assertEquals(TOP, Run.look(columns.run(i + 1)));
				}
			}
		}
		assertTrue(trunks > 40 && trunks < 100, trunks + " trunks");
	}

	@Test
	void waitsForPlacesOnlyOnce() {
		var count = new AtomicInteger();
		var ground = new Sketch.Ground(BIOME, TOP, SOIL, ROCK, BED, List.of());
		var waiting = new ArrayDeque<Runnable>();
		var sketch = new Sketch(new Sketch.World(() -> (x, z) -> {
			count.incrementAndGet();
			return Sketch.place(80, false, 0);
		}, number -> ground, Cells.WATER, Cells.SNOW, ICE, SEA), waiting::add);
		var missing = sketch.prepare(TileKey.of(0, 0, 0), TileKey.of(1, 1, 1));
		assertNotNull(missing);
		assertTrue(!missing.isDone());
		assertEquals(1, waiting.size());
		waiting.remove().run();
		assertTrue(missing.isDone());
		int once = count.get();
		assertNull(sketch.prepare(TileKey.of(0, 0, 0), TileKey.of(3, 0, 1)));
		assertEquals(once, count.get());
	}

	@Test
	void staysOutOfItIfTheGeneratorFails() {
		var sketch = new Sketch(new Sketch.World(() -> (x, z) -> {
			throw new IllegalStateException("a mod");
		}, number -> null, Cells.WATER, Cells.SNOW, ICE, SEA), Runnable::run);
		assertNull(sketch.prepare(TileKey.of(0, 0, 0)));
		assertEquals(Columns.unknown(TileKey.SIDE), sketch.fill(TileKey.of(0, 0, 0), null, MEANING));
	}
}
