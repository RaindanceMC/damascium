package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.LongSupplier;
import org.junit.jupiter.api.Test;

class TimeBudgetTest {
	private static final long MICRO = 1_000;

	private final TimeBudget budget = new TimeBudget(0);

	@Test
	void shortFramesGetTheLeast() {
		budget.beginFrame(500 * MICRO, false);
		assertLasts(2_000, budget::uploadEnd);
		assertLasts(1_000, budget::copyEnd);
		assertLasts(40, budget::spareEnd);
	}

	@Test
	void longFramesMaySpendMore() {
		budget.beginFrame(18_000 * MICRO, false);
		assertLasts(3_000, budget::uploadEnd);
		assertLasts(3_000, budget::copyEnd);
		assertLasts(1_000, budget::spareEnd);
	}

	@Test
	void nothingStallsAfterABreak() {
		budget.beginFrame(10_000_000 * MICRO, true);
		assertLasts(5_000, budget::uploadEnd);
		assertLasts(5_000, budget::copyEnd);
		assertLasts(1_000, budget::spareEnd);
	}

	@Test
	void holesGetFilledFaster() {
		budget.beginFrame(500 * MICRO, true);
		assertLasts(250, budget::spareEnd);
		budget.beginFrame(3_300 * MICRO, true);
		assertLasts(700, budget::spareEnd);
	}

	@Test
	void busyFramesLeaveTheRestToTheNextOne() {
		budget.beginFrame(1_500 * MICRO, false);
		assertFalse(budget.putOff(100 * MICRO));
		assertTrue(budget.putOff(700 * MICRO));
		assertFalse(budget.putOff(700 * MICRO), "nothing waits for more than one frame");
		assertTrue(budget.putOff(700 * MICRO));
	}

	@Test
	void whatALongFrameHardlyNoticesPutsOffNothing() {
		budget.beginFrame(12_000 * MICRO, false);
		assertFalse(budget.putOff(2_000 * MICRO));
		assertTrue(budget.putOff(5_000 * MICRO));
	}

	private static void assertLasts(long micros, LongSupplier end) {
		long before = System.nanoTime();
		long until = end.getAsLong();
		long after = System.nanoTime();
		assertTrue(until - before >= micros * MICRO && until - after <= micros * MICRO, (until - before) / MICRO + " instead of " + micros);
	}
}
