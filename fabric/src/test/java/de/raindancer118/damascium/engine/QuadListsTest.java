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
}
