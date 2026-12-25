package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import org.junit.jupiter.api.Test;

/** Lemma 50. */
class GpuClockTest {
	/** Stamps of a frame at most: its end, the wanted mark, all marks, and both ends of what three stopwatches and the readout take. */
	private static final int PER_FRAME = 2 + FrameStart.MOST_MARKS + 1 + 2 * 4 + 1;

	@Test
	void allThatAreKeptHaveAPlaceOfTheirOwn() {
		long next = 5_000_000_000L;
		var places = new BitSet();
		for (long stamp = next - 1; GpuClock.isKept(stamp, next); stamp--) {
			assertFalse(places.get(GpuClock.slot(stamp)));
			places.set(GpuClock.slot(stamp));
		}
		assertEquals(GpuClock.KEPT, places.cardinality());
	}

	/** The driver takes in three frames, and what is behind them may still be asked for. */
	@Test
	void nothingOnItsWayIsOverwritten() {
		assertTrue(5 * PER_FRAME <= GpuClock.KEPT, PER_FRAME + " per frame");
	}
}
