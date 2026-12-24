package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class GpuWaitTest {
	private static final long MILLI = 1_000_000;

	/** @return {how late it noticed, how often it looked} */
	private static long[] await(GpuWait naps, long length) {
		long now = 0;
		long looks = 1;
		while (now < length) {
			now += naps.next(now);
			looks++;
		}
		naps.over(now);
		return new long[] {now - length, looks};
	}

	private static GpuWait used(long length) {
		var naps = new GpuWait();
		for (int i = 0; i < 200; i++) {
			await(naps, length);
		}
		return naps;
	}

	@Test
	void aWaitLikeTheLastOnesTakesAFewNaps() {
		var wait = await(used(8 * MILLI), 8 * MILLI);
		assertTrue(wait[0] <= GpuWait.SHORTEST_NANOS, "late by " + wait[0]);
		assertTrue(wait[1] <= 20, wait[1] + " looks");
	}

	@Test
	void lateByAtMostAQuarterOfTheSurprise() {
		var random = new Random(5);
		for (int i = 0; i < 20_000; i++) {
			long usual = random.nextLong(16 * MILLI);
			long length = random.nextLong(16 * MILLI);
			var naps = used(usual);
			long bound = Math.max(GpuWait.SHORTEST_NANOS,
					Math.min(GpuWait.LONGEST_NANOS, (usual + GpuWait.SHORTEST_NANOS - length) / 4 + 1));
			long late = await(naps, length)[0];
			assertTrue(late <= bound, usual + " then " + length + ": late by " + late + " instead of " + bound);
		}
	}

	@Test
	void aShorterWaitCountsAtOnceAndALongerOneSlowly() {
		var naps = used(8 * MILLI);
		naps.over(2 * MILLI);
		assertEquals(MILLI / 2, naps.next(0));
		naps.over(10 * MILLI);
		assertEquals(3 * MILLI / 4, naps.next(0));
	}

	@Test
	void whatIsOverSoonIsNotSleptThrough() {
		assertTrue(new GpuWait().isShort());
		assertTrue(used(0).isShort());
		assertFalse(used(MILLI).isShort());
	}

	@Test
	void aWaitOfNothingIsForgottenAfterAWhile() {
		var naps = used(8 * MILLI);
		naps.over(0);
		assertTrue(naps.isShort());
		for (int i = 0; i < 40; i++) {
			await(naps, 8 * MILLI);
		}
		assertTrue(await(naps, 8 * MILLI)[1] <= 20);
	}
}
