package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class ArrivalsTest {
	private static final long WAIT = 10;

	private final Arrivals arrivals = new Arrivals(WAIT);
	private final LongOpenHashSet lit = new LongOpenHashSet();
	private final LongArrayList taken = new LongArrayList();

	private List<Long> take(long now) {
		taken.clear();
		arrivals.take(now, lit::contains, taken::add);
		return taken;
	}

	@Test
	void waitsForTheLight() {
		arrivals.add(1, 0);
		arrivals.add(2, 0);
		lit.add(2);
		assertEquals(List.of(), take(WAIT));
		assertEquals(List.of(2L), take(WAIT + 1));
		lit.add(1);
		assertEquals(List.of(), take(2 * WAIT + 1));
		assertEquals(List.of(1L), take(2 * WAIT + 2));
		assertTrue(arrivals.isEmpty());
	}

	@Test
	void aChunkThatComesAgainWaitsAgain() {
		lit.add(1);
		arrivals.add(1, 0);
		arrivals.add(1, 5);
		assertEquals(List.of(), take(WAIT + 1));
		assertEquals(List.of(1L), take(WAIT + 6));
	}

	@Test
	void knowsWhetherAChunkIsNew() {
		arrivals.add(1, 0);
		assertTrue(arrivals.remove(1));
		assertFalse(arrivals.remove(1));
	}
}
