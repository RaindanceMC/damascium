package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ListingTest {
	private final Random random = new Random(4);
	private final Listing listing = new Listing();

	private int[] section(int most) {
		return random.ints(Layer.OPAQUE, 0, most).toArray();
	}

	/** What pick.csh does with the frame, for all quads in groups of up to 32. */
	private boolean[] fill(int[] frame, int[] quads, double known) {
		var listed = new boolean[listing.length()];
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			int first = (int) (Listing.offset(layer, listing.chunks) / 4);
			var total = new int[2];
			for (int left = quads[layer]; left > 0; ) {
				int count = Math.min(left, 1 + random.nextInt(32));
				left -= count;
				boolean fresh = random.nextDouble() >= known;
				int start = total[fresh ? 1 : 0];
				total[fresh ? 1 : 0] += count;
				for (int i = start; i < start + count; i++) {
					int chunk = i / Listing.CHUNK;
					int draw = first + 5 * (fresh ? 2 * listing.chunks - 1 - chunk : chunk);
					frame[draw] += 6;
					frame[draw + 2] -= fresh ? 6 : 0;
				}
			}
			// Together the draws have to show every place that was filled, in ascending order
			int behind = listing.starts[layer];
			for (int draw = first; draw < first + 10 * listing.chunks; draw += 5) {
				assertEquals(1, frame[draw + 1]);
				assertEquals(0, frame[draw + 4]);
				assertTrue(frame[draw] <= 6 * Listing.CHUNK);
				int from = frame[draw + 3] / 4 + frame[draw + 2] / 6;
				if (frame[draw] == 0) {
					continue;
				}
				assertTrue(from >= behind);
				behind = from + frame[draw] / 6;
				assertTrue(behind <= listing.starts[layer + 1]);
				Arrays.fill(listed, from, behind, true);
			}
			assertEquals(quads[layer], total[0] + total[1]);
		}
		return listed;
	}

	@Test
	void everyPlaceIsDrawn() {
		for (int most : new int[]{3, 100, 40_000}) {
			var all = new int[Layer.OPAQUE];
			for (int i = 0; i < 12; i++) {
				var section = section(most);
				listing.account(section, 1);
				Arrays.setAll(all, layer -> all[layer] + section[layer]);
				var frame = listing.renew();
				if (frame == null) {
					continue;
				}
				for (double known : new double[]{0, 0.5, 1}) {
					for (boolean place : fill(frame.clone(), all, known)) {
						assertTrue(place);
					}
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

	@Test
	void onlyChangesNeedAnotherFrame() {
		assertNotNull(listing.renew());
		assertNull(listing.renew());
		listing.account(new int[Layer.OPAQUE], 1);
		assertNull(listing.renew());
		var section = new int[Layer.OPAQUE];
		section[1] = 40;
		listing.account(section, 1);
		assertEquals(5 * 2 * Layer.OPAQUE + 12, listing.renew().length);
		var starts = new int[4];
		Arrays.fill(starts, 2, 4, 40);
		assertArrayEquals(starts, listing.starts);
		listing.account(section, -1);
		assertNotNull(listing.renew());
		assertEquals(0, listing.length());
		assertEquals(0, listing.blocks);
	}
}
