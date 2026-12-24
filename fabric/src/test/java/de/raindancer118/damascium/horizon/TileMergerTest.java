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
			var merged = merger.merge(from);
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
			var merged = merger.merge(from);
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
		assertEquals(above != 0 && !Run.isClear(above) ? 0 : sky << 4 | blocks, Run.light(run));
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
			tile = merger.merge(tile);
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
		var merged = merger.merge(Columns.unknown(SIDE).with(2, 4, part));
		for (int column = 0; column < merged.side * merged.side; column++) {
			int x = column % merged.side;
			int z = column / merged.side;
			assertEquals(x >= 1 && x <= 2 && z >= 2 && z <= 3, merged.isKnown(column));
		}
		assertEquals(Columns.unknown(SIDE), Columns.unknown(SIDE).with(0, 0, Columns.unknown(5)));
	}
}
