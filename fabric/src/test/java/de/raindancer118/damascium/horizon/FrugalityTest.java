package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class FrugalityTest {
	private static final long MEGABYTE = 1L << 20;
	private static final long SECOND = TimeUnit.SECONDS.toNanos(1);

	private final Frugality frugality = new Frugality(0);

	@Test
	void leavesTheWishOfThePlayerAloneWhileThereIsRoom() {
		for (int second = 0; second < 100; second++) {
			assertFalse(frugality.look(second * SECOND, 600 * MEGABYTE, 500 * MEGABYTE));
		}
		assertFalse(frugality.look(200 * SECOND, Long.MAX_VALUE, 500 * MEGABYTE), "a driver that does not tell");
		assertEquals(1, frugality.factor());
	}

	@Test
	void getsCoarserStepByStepAndNotForever() {
		assertTrue(frugality.look(SECOND, 100 * MEGABYTE, 500 * MEGABYTE), "the first time at once");
		assertEquals(1.5, frugality.factor());
		assertFalse(frugality.look(2 * SECOND, 100 * MEGABYTE, 500 * MEGABYTE), "what is gone takes a while to be free");
		for (int second = 3; second < 200; second++) {
			frugality.look(second * SECOND, 0, 500 * MEGABYTE);
		}
		assertEquals(Math.pow(1.5, 4), frugality.factor(), 1E-9);
	}

	/** Otherwise it would go to and fro. With cells of 1.5 times the size, land takes less than half of the memory. */
	@Test
	void onlyGetsFinerIfThatFits() {
		long taken = 200 * MEGABYTE;
		frugality.look(SECOND, 100 * MEGABYTE, 450 * MEGABYTE);
		for (int second = 2; second < 100; second++) {
			assertFalse(frugality.look(second * SECOND, 700 * MEGABYTE, taken), "finer land would leave less than what stays free");
		}
		assertTrue(frugality.look(100 * SECOND, 800 * MEGABYTE, taken));
		assertEquals(1, frugality.factor());
		long left = 800 * MEGABYTE - (long) (taken * (1.5 * 1.5 - 1));
		assertFalse(frugality.look(200 * SECOND, left, 450 * MEGABYTE), "and stays like that");
	}

	@Test
	void waitsBeforeItGetsFiner() {
		frugality.look(SECOND, 100 * MEGABYTE, 450 * MEGABYTE);
		assertFalse(frugality.look(10 * SECOND, 4000 * MEGABYTE, 200 * MEGABYTE));
		assertTrue(frugality.look(60 * SECOND, 4000 * MEGABYTE, 200 * MEGABYTE));
	}
}
