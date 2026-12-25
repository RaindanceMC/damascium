package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import org.junit.jupiter.api.Test;

/** Lemma 50. */
class GpuClockTest {
	/** Stamps of a frame at most: both ends of what three stopwatches and the readout take, and that of the corners. */
	private static final int PER_FRAME = 2 * 4 + 1;
	/** Only one of many frames has these. */
	private static final int MARKS = FrameStart.MOST_MARKS + 1;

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

	/** Times are written two frames later, the driver takes in three of them, and what is behind may still be asked for. */
	@Test
	void nothingOnItsWayIsOverwritten() {
		assertTrue((2 + 3 + 1) * PER_FRAME + MARKS <= GpuClock.KEPT);
	}
}
