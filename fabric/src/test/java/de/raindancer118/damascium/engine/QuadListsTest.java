package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class QuadListsTest {
	private final Random random = new Random(4);
	private final QuadLists listing = new QuadLists();

	private int[] section(int most) {
		return random.ints(Layer.OPAQUE, 0, most).toArray();
	}

	/** What pick.csh puts where, in blocks of up to 32. Adds up how many quads there are per layer and kind. */
	private boolean[] fill(int[] quads, double known, int[] totals) {
		var filled = new boolean[listing.length()];
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			for (int left = quads[layer]; left > 0;) {
				int count = Math.min(left, 1 + random.nextInt(32));
				left -= count;
				boolean fresh = random.nextDouble() >= known;
				int kind = fresh ? 3 + layer : layer;
				int start = fresh ? listing.starts[layer + 1] - count - totals[kind] : listing.starts[layer] + totals[kind];
				totals[kind] += count;
				for (int i = start; i < start + count; i++) {
					assertFalse(filled[i]);
					filled[i] = true;
				}
			}
		}
		return filled;
	}

	/** What tally.csh does with the frame. */
	private void tally(int[] frame, int[] totals) {
		int draws = (int) (QuadLists.offset(0, listing.chunks) / 4);
		for (int place = 0; place < 2 * Layer.OPAQUE * listing.chunks; place++) {
			int layer = place / 2 % Layer.OPAQUE;
			boolean fresh = place % 2 != 0;
			int chunk = place / (2 * Layer.OPAQUE);
			int quads = Math.min(Math.max(totals[fresh ? 3 + layer : layer] - chunk * QuadLists.CHUNK, 0), QuadLists.CHUNK);
			int draw = draws + 5 * (fresh ? (2 * layer + 2) * listing.chunks - 1 - chunk : 2 * layer * listing.chunks + chunk);
			frame[draw] = 6 * quads;
			if (fresh) {
				frame[draw + 2] = 6 * (QuadLists.CHUNK - quads);
			}
		}
	}

	private boolean[] drawn(int[] frame) {
		var drawn = new boolean[listing.length()];
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			int first = (int) (QuadLists.offset(layer, listing.chunks) / 4);
			int behind = listing.starts[layer];
			for (int draw = first; draw < first + 10 * listing.chunks; draw += 5) {
				assertEquals(1, frame[draw + 1]);
				assertEquals(0, frame[draw + 4]);
				assertTrue(frame[draw + 2] >= 0 && frame[draw + 2] + frame[draw] <= 6 * QuadLists.CHUNK);
				if (frame[draw] == 0) {
					continue;
				}
				int from = frame[draw + 3] / 4 + frame[draw + 2] / 6;
				assertTrue(from >= behind, "in ascending order");
				behind = from + frame[draw] / 6;
				assertTrue(behind <= listing.starts[layer + 1]);
				Arrays.fill(drawn, from, behind, true);
			}
		}
		return drawn;
	}

	@Test
	void everyPlaceIsDrawn() {
		for (int most : new int[] {3, 100, 40_000}) {
			var all = new int[Layer.OPAQUE];
			for (int i = 0; i < 12; i++) {
				var section = section(most);
				listing.account(section, 1);
				Arrays.setAll(all, layer -> all[layer] + section[layer]);
				var frame = listing.renew();
				if (frame == null) {
					continue;
				}
				for (double known : new double[] {0, 0.5, 1}) {
					var totals = new int[6];
					var places = fill(all, known, totals);
					var draws = frame.clone();
					tally(draws, totals);
					assertArrayEquals(places, drawn(draws));
				}
			}
			listing.account(all, -1);
			for (int i = 0; i < 11; i++) {
				listing.account(new int[Layer.OPAQUE], -1);
			}
			assertNotNull(listing.renew());
			assertEquals(0, listing.length());
		}
	}

	/** Not everything is visible. What is left out in the middle must not be drawn. */
	@Test
	void onlyFilledPlacesAreDrawn() {
		var all = new int[Layer.OPAQUE];
		Arrays.fill(all, 200_000);
		listing.account(all, 1);
		var frame = listing.renew();
		for (int turn = 0; turn < 40; turn++) {
			var some = random.ints(Layer.OPAQUE, 0, turn % 4 == 0 ? 60 : 200_001).toArray();
			var totals = new int[6];
			var places = fill(some, random.nextDouble(), totals);
			var draws = frame.clone();
			tally(draws, totals);
			assertArrayEquals(places, drawn(draws));
		}
	}

	@Test
	void onlyChangesNeedAnotherFrame() {
		assertNotNull(listing.renew());
		assertNull(listing.renew());
		listing.account(new int[Layer.OPAQUE], 1);
		assertNull(listing.renew());
		var section = new int[Layer.OPAQUE];
		section[1] = 40;
		listing.account(section, 1);
		assertEquals(5 * 2 * Layer.OPAQUE + 7 * QuadLists.COUNTER_BYTES / 4, listing.renew().length);
		var starts = new int[4];
		Arrays.fill(starts, 2, 4, 40);
		assertArrayEquals(starts, listing.starts);
		listing.account(section, -1);
		assertNotNull(listing.renew());
		assertEquals(0, listing.length());
		assertEquals(0, listing.blocks);
	}

	/** Whoever knows what could be in the picture gets away with a shorter list. */
	@Test
	void oneThatIsShorterStillHoldsTheWholePicture() {
		var all = new int[Layer.OPAQUE];
		Arrays.fill(all, 3_000_000);
		listing.account(all, 1);
		int[] frame = null;
		for (int turn = 0; turn < 400; turn++) {
			var most = random.ints(Layer.OPAQUE, 0, turn < 200 ? 200_000 : 20_000).toArray();
			listing.expect(most, turn * QuadLists.PATIENCE / 50);
			var next = listing.renew();
			frame = next == null ? frame : next;
			if (turn % 10 == 0) {
				var some = new int[Layer.OPAQUE];
				Arrays.setAll(some, layer -> partOf(most[layer]));
				var totals = new int[6];
				var places = fill(some, random.nextDouble(), totals);
				var draws = frame.clone();
				tally(draws, totals);
				assertArrayEquals(places, drawn(draws));
			}
			assertTrue(listing.length() <= 3 * 250_032);
		}
		listing.account(all, -1);
		listing.renew();
		assertEquals(0, listing.length());
	}

	private int partOf(int most) {
		return random.nextInt(3) == 0 ? most : random.nextInt(most + 1);
	}

	/** Getting memory and giving it back takes time, so a quick look at the ground changes nothing. */
	@Test
	void aShorterListComesOnlyAfterAWhile() {
		var all = new int[Layer.OPAQUE];
		all[0] = 3_000_000;
		listing.account(all, 1);
		listing.expect(new int[] {800_000, 0, 0}, 0);
		assertNotNull(listing.renew());
		assertEquals(1_000_000, listing.length());
		listing.expect(new int[] {1_000_000, 0, 0}, 1);
		assertNull(listing.renew());
		long before = QuadLists.PATIENCE;
		for (long now : new long[] {2, before / 2, before}) {
			listing.expect(new int[] {80_000, 0, 0}, now);
			assertNull(listing.renew());
		}
		listing.expect(new int[] {900_000, 0, 0}, before);
		listing.expect(new int[] {80_000, 0, 0}, 2 * before - 1);
		assertNull(listing.renew());
		listing.expect(new int[] {80_000, 0, 0}, 2 * before);
		assertNotNull(listing.renew());
		assertEquals(100_000, listing.length());
		listing.expect(new int[] {100_032, 0, 0}, 2 * before);
		assertNotNull(listing.renew());
		assertEquals(125_056, listing.length());
	}
}
