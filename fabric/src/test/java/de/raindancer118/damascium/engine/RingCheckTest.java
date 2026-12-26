package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.raindancer118.damascium.engine.RingCheck.Verdict;
import org.junit.jupiter.api.Test;

class RingCheckTest {
	private static final int MANY = 4 * RingCheck.ENOUGH;

	@Test
	void aPackThatDrawsFarTerrainEverywhereFillsTheRing() {
		assertEquals(Verdict.FILLED, RingCheck.judge(MANY, MANY, 0, 0));
		// Some pixels show a leaf nearby and the ground behind it far away
		assertEquals(Verdict.FILLED, RingCheck.judge(MANY, MANY * 9 / 10, MANY, MANY));
	}

	@Test
	void aPackThatBeginsAtTheRenderDistanceDoesNot() {
		assertEquals(Verdict.OPEN, RingCheck.judge(MANY, MANY / 8, 0, 0));
	}

	@Test
	void waterCountsForItself() {
		assertEquals(Verdict.OPEN, RingCheck.judge(10 * MANY, 10 * MANY, MANY, 0));
		assertEquals(Verdict.FILLED, RingCheck.judge(0, 0, MANY, MANY));
	}

	@Test
	void aFewPixelsProveNothing() {
		assertEquals(Verdict.UNKNOWN, RingCheck.judge(RingCheck.ENOUGH - 1, 0, RingCheck.ENOUGH - 1, 0));
		assertEquals(Verdict.FILLED, RingCheck.judge(MANY, MANY, RingCheck.ENOUGH - 1, 0));
	}
}
