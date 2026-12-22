package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Lemma 12, played through with numbers. */
class AheadTest {
	private static final double SPIN = 0.15;
	/** By how much a nap may be too long */
	private static final double LATE = 0.14;

	private record Result(double frame, double delay) {
	}

	/** @param waiting how many finished frames may pile up */
	private static Result play(double processor, double card, int waiting) {
		int frames = 1000;
		var done = new double[frames];
		double free = 0;
		double delay = 0;
		for (int n = 0; n < frames; n++) {
			int before = n - 1 - waiting;
			double wait = before >= 0 ? done[before] - free : 0;
			double start = wait <= 0 ? free : done[before] + (wait > SPIN ? LATE : 0);
			free = start + processor;
			done[n] = Math.max(free, n > 0 ? done[n - 1] : 0) + card;
			delay = done[n] - start;
		}
		return new Result((done[frames - 1] - done[frames / 2]) / (frames - 1 - frames / 2), delay);
	}

	@Test
	void theCardStaysBusyAndTheDelayShrinks() {
		for (double processor = 0.5; processor < 10; processor += 0.01) {
			var one = play(processor, 10, 1);
			assertEquals(10, one.frame, 1e-9, "processor " + processor);
			assertTrue(one.delay <= 20 + 1e-9);
			assertEquals(10, play(processor, 10, 3).frame, 1e-9);
			// Closer to 10 it takes longer than this until so many wait
			assertTrue(processor > 9 || play(processor, 10, 3).delay > 39);
		}
	}

	@Test
	void aSlowProcessorNeverWaits() {
		for (double processor = 10; processor < 30; processor += 0.5) {
			var one = play(processor, 10, 1);
			assertEquals(processor, one.frame, 1e-9);
			assertEquals(processor + 10, one.delay, 1e-9);
		}
	}

	@Test
	void waitsForTheFrameBeforeTheLast() {
		assertTrue(Ahead.mayStart(1, 0, 0));
		assertFalse(Ahead.mayStart(2, 0, 0));
		assertTrue(Ahead.mayStart(2, 1, 0));
		assertTrue(Ahead.mayStart(2, 2, 0));
	}

	@Test
	void theNumbersMayWrapAround() {
		assertTrue(Ahead.mayStart(Integer.MIN_VALUE, Integer.MAX_VALUE, 0));
		assertFalse(Ahead.mayStart(Integer.MIN_VALUE + 1, Integer.MAX_VALUE, 0));
	}

	@Test
	void aSecondFrameMayWaitWhenTheCardRanDry() {
		assertFalse(Ahead.mayStart(2, 0, 2 * 16));
		assertTrue(Ahead.mayStart(2, 0, 2 * 16 + 1));
		assertFalse(Ahead.mayStart(3, 0, 1000));

		int once = Ahead.lateness(0, true);
		assertFalse(Ahead.mayStart(2, 0, once));
		int thrice = Ahead.lateness(Ahead.lateness(once, true), true);
		for (int frame = 0; frame < 600; frame++) {
			assertTrue(Ahead.mayStart(2, 0, thrice));
			thrice = Ahead.lateness(thrice, false);
		}
		assertFalse(Ahead.mayStart(2, 0, thrice));
		assertEquals(0, Ahead.lateness(0, false));
	}

	/** The processor needs 10 of the card's 11 ms on average, but sometimes 6 and sometimes 14. */
	@Test
	void anUnsteadyProcessorCostsNoFrames() {
		double one = unsteady(false);
		double rule = unsteady(true);
		assertTrue(one > 11.5, "one waiting: " + one);
		assertTrue(rule < 11.05, "with the rule: " + rule);
	}

	private static double unsteady(boolean rule) {
		var random = new java.util.Random(1);
		int frames = 20_000;
		var done = new double[frames];
		double free = 0;
		int lateness = 0;
		for (int n = 0; n < frames; n++) {
			int before = n - 1 - (Ahead.mayStart(2, 0, lateness) ? 2 : 1);
			double start = before >= 0 ? Math.max(free, done[before]) : free;
			free = start + 6 + 8 * random.nextDouble();
			boolean idle = n > 0 && done[n - 1] <= free;
			lateness = rule ? Ahead.lateness(lateness, idle) : 0;
			done[n] = Math.max(free, n > 0 ? done[n - 1] : 0) + 11;
		}
		return done[frames - 1] / frames;
	}
}
