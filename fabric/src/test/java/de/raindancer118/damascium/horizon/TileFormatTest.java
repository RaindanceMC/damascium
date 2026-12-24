package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TileFormatTest {
	private static final int SIDE = 16;

	private final Random random = new Random(13);

	private Columns withCovers(int height) {
		var plain = Cells.columns(random, SIDE, height);
		var to = new Columns.Writer(SIDE);
		for (int column = 0; column < SIDE * SIDE; column++) {
			for (int i = plain.first(column); i < plain.end(column); i++) {
				long run = plain.run(i);
				int look = Run.look(run) * 100_000;
				to.add(Run.of(Run.bottom(run), Run.top(run), look, Run.detail(run), Run.light(run), random.nextInt(4), Run.isClear(run)));
			}
			to.endColumn(random.nextInt(9) == 0 ? Columns.UNKNOWN : 300 * random.nextInt(4));
		}
		return to.finish();
	}

	@Test
	void whatIsStoredComesBack() {
		for (int round = 0; round < 50; round++) {
			var columns = withCovers(1 + random.nextInt(400));
			var stored = TileFormat.of(columns, cover -> 5000 + cover);
			assertEquals(columns, stored.columns(SIDE, look -> look - 5000));
		}
	}

	@Test
	void plantsComeBackAsWell() {
		for (int round = 0; round < 50; round++) {
			int height = 1 + random.nextInt(400);
			var columns = Cells.grown(withCovers(height), random, height);
			var back = TileFormat.of(columns, cover -> 5000 + cover).columns(SIDE, look -> look - 5000);
			assertEquals(columns, back);
			assertEquals(columns.size(), back.size());
		}
	}

	/** Then the names can be looked up again, whatever numbers they have by now. */
	@Test
	void theListsNameEverythingOnce() {
		var stored = TileFormat.of(withCovers(300), cover -> 5000 + cover);
		assertArrayEquals(new int[] {5001, 5002, 5003}, Arrays.stream(stored.covers()).sorted().toArray());
		assertArrayEquals(new int[] {0, 300, 600, 900}, Arrays.stream(stored.biomes()).sorted().toArray());
		assertArrayEquals(new int[] {100_000, 200_000, 300_000, 700_000}, Arrays.stream(stored.looks()).sorted().toArray());
	}

	@Test
	void damagedOnesAreFound() {
		var stored = TileFormat.of(withCovers(50), cover -> cover);
		var half = new TileFormat(Arrays.copyOf(stored.cells(), stored.cells().length / 2), stored.looks(), stored.covers(),
				stored.biomes());
		assertThrows(IndexOutOfBoundsException.class, () -> half.columns(SIDE, look -> look));
	}
}
