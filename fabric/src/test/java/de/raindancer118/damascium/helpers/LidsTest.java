package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LidsTest {
	/** What the renderer of chests makes of it, as a share of a quarter turn. */
	private static float cubed(float open) {
		float left = 1 - open;
		return 1 - left * left * left;
	}

	/** Closed chests are repeated from a recording, so not even the last bit may differ. */
	@Test
	void closedAndOpenAreWhereTheyAlwaysWere() {
		assertEquals(0F, Lids.eased(0));
		assertEquals(1F, Lids.eased(1));
		assertEquals(0F, Lids.beforeCubing(Lids.eased(0)));
		assertEquals(1F, cubed(Lids.beforeCubing(Lids.eased(1))));
	}

	@Test
	void theyGoALittleTooFarOnceAndComeBack() {
		float most = 0;
		int turns = 0;
		float last = 0;
		boolean isRising = true;
		for (int i = 1; i <= 1000; i++) {
			float now = Lids.eased(i / 1000F);
			assertTrue(now >= 0, "goes through the bottom");
			assertTrue(Math.abs(now - last) < 0.004, "jumps at " + i);
			if (now < last == isRising && now != last) {
				isRising = !isRising;
				turns++;
			}
			most = Math.max(most, now);
			last = now;
		}
		assertEquals(1, turns);
		assertEquals(1 + 4 / 90F, most, 0.002);
	}

	@Test
	void theyStartAndEndSoftly() {
		assertTrue(Lids.eased(0.02F) < 0.01);
		assertEquals(1, Lids.eased(0.98F), 0.002);
	}

	@Test
	void chestsGetTheSameCurve() {
		for (float open = 0; open <= 1; open += 0.01F) {
			assertEquals(Lids.eased(open), cubed(Lids.beforeCubing(Lids.eased(open))), 1e-5);
		}
	}
}
