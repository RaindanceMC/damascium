package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The lemma is in docs/proof/horizon.md, 2. */
class TileMergerTest {
	private static final int SIDE = 16;
	private static final int HEIGHT = 30;

	private final Random random = new Random(3);
	private final TileMerger merger = new TileMerger();

	@Test
	void aCellIsSolidIfAnyOfTheEightWas() {
		for (int round = 0; round < 50; round++) {
			var from = Cells.columns(random, SIDE, HEIGHT);
			var merged = merger.merge(from, 0);
			for (int i = 0; i < SIDE / 2 * SIDE / 2 * HEIGHT; i++) {
				check(from, merged, i % (SIDE / 2), i / (SIDE / 2 * SIDE / 2), i / (SIDE / 2) % (SIDE / 2));
			}
		}
	}

	private static void check(Columns from, Columns merged, int x, int y, int z) {
		boolean isSolid = false;
		boolean isClear = false;
		var looks = new HashSet<Integer>();
		for (int i = 0; i < 8; i++) {
			long run = Cells.run(from, 2 * x + (i & 1), 2 * y + (i >> 2), 2 * z + (i >> 1 & 1));
			isSolid |= run != 0 && !Run.isClear(run);
			isClear |= run != 0 && Run.isClear(run);
			looks.add(run == 0 ? 0 : Run.look(run));
		}
		long run = Cells.run(merged, x, y, z);
		assertEquals(isSolid || isClear, run != 0);
		assertEquals(isSolid, run != 0 && !Run.isClear(run));
		assertTrue(looks.contains(run == 0 ? 0 : Run.look(run)));
	}

	@Test
	void itStaysAsLightAsItWas() {
		for (int round = 0; round < 50; round++) {
			var from = Cells.columns(random, SIDE, HEIGHT);
			var merged = merger.merge(from, 0);
			for (int column = 0; column < merged.side * merged.side; column++) {
				for (int i = merged.first(column); i < merged.end(column); i++) {
					checkLight(from, merged, column % merged.side, column / merged.side, merged.run(i));
				}
			}
		}
	}

	private static void checkLight(Columns from, Columns merged, int x, int z, long run) {
		int sky = 0;
		int blocks = 0;
		for (int i = 0; i < 4; i++) {
			int below = (2 * z + (i >> 1)) * SIDE + 2 * x + (i & 1);
			for (int at = from.first(below); at < from.end(below); at++) {
				if (Run.top(from.run(at)) + 1 >> 1 == Run.top(run)) {
					sky = Math.max(sky, Run.light(from.run(at)) >> 4);
					blocks = Math.max(blocks, Run.light(from.run(at)) & 15);
				}
			}
		}
		long above = Cells.run(merged, x, Run.top(run), z);
		boolean isDark = sky == 0 && (above != 0 || !isLit(from, x, z, 2 * Run.top(run)));
		assertEquals(above != 0 && !Run.isClear(above) ? 0 : (isDark ? 0 : Math.max(1, sky)) << 4 | blocks, Run.light(run));
	}

	/** @return whether the gap at this height is lit in any of the four columns */
	private static boolean isLit(Columns from, int x, int z, int height) {
		for (int i = 0; i < 4; i++) {
			int y = height;
			long floor = 0;
			while (y > 0 && floor == 0) {
				floor = Cells.run(from, 2 * x + (i & 1), --y, 2 * z + (i >> 1));
			}
			if (floor == 0 || !Run.isDark(floor)) {
				return true;
			}
		}
		return false;
	}

	/** What can be seen is what gives a cell its look. */
	@Test
	void buriedBlocksOnlyCountAmongThemselves() {
		for (int looks = 0; looks < 256; looks++) {
			var from = new Columns.Writer(2);
			for (int column = 0; column < 4; column++) {
				from.add(Run.of(1, 2, looks >> 2 * column & 1, 0, 0, 0, false));
				from.add(Run.of(0, 1, looks >> 2 * column + 1 & 1, 0, 0, 0, false));
				from.endColumn(0);
			}
			assertEquals(looks == 0 ? Run.BURIED : 1, Run.look(merger.merge(from.finish(), 0).run(0)));
		}
	}

	/** Otherwise there would be a slit below the water wherever two levels meet. */
	@Test
	void seasDoNotRise() {
		for (int height = 1; height < 70; height++) {
			var sea = new Columns.Writer(64);
			for (int column = 0; column < 64 * 64; column++) {
				sea.add(Run.of(0, column % 3 == 0 ? Math.max(1, height - 1) : height, Cells.WATER, 0, 0xF0, 0, true));
				sea.endColumn(0);
			}
			var tile = sea.finish();
			for (int level = 0; level < 5; level++) {
				tile = merger.merge(tile, level);
				long run = tile.run(0);
				int surface = (Run.top(run) << level + 1) - Run.drop(run) * Run.dropStep(level + 1);
				assertTrue(surface >= height && surface < height + Run.dropStep(level + 1), height + " at " + level + ": " + surface);
			}
		}
	}

	/** Rounding must not add up. */
	@Test
	void itStaysAsShadyAsItWasOnAverage() {
		var flat = new Columns.Writer(64);
		long sum = 0;
		for (int column = 0; column < 64 * 64; column++) {
			int shade = random.nextInt(3);
			sum += shade;
			flat.add(Run.of(0, 8, 1, shade, 0xF0, 0, false));
			flat.endColumn(0);
		}
		double before = sum / 4096.0;
		var tile = flat.finish();
		for (int side = 32; side >= 8; side /= 2) {
			tile = merger.merge(tile, 0);
			double after = 0;
			for (int column = 0; column < side * side; column++) {
				after += (double) Run.shade(tile.run(tile.first(column))) / (side * side);
			}
			assertEquals(before, after, 0.08);
		}
	}

	@Test
	void whatNobodyKnowsStaysUnknownAndHidesNothingThatIsKnown() {
		var part = Cells.columns(random, 3, HEIGHT);
		var merged = merger.merge(Cells.with(Columns.unknown(SIDE), 2, 4, part), 0);
		for (int column = 0; column < merged.side * merged.side; column++) {
			int x = column % merged.side;
			int z = column / merged.side;
			assertEquals(x >= 1 && x <= 2 && z >= 2 && z <= 3, merged.isKnown(column));
		}
	}
}
