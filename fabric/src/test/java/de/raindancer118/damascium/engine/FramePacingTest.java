package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** Lemma 12, played through with numbers. */
class FramePacingTest {
	private static final double SPIN = 0.15;
	/** By how much a nap may be too long. */
	private static final double LATE = 0.14;

	private record Result(double frame, double delay) {}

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
		assertTrue(FramePacing.mayStart(1, 0, 1));
		assertFalse(FramePacing.mayStart(2, 0, 1));
		assertTrue(FramePacing.mayStart(2, 1, 1));
		assertTrue(FramePacing.mayStart(2, 2, 1));
		assertTrue(FramePacing.mayStart(2, 0, 2));
		assertFalse(FramePacing.mayStart(3, 0, 2));
	}

	@Test
	void waitsForTheMarkOfTheLastFrame() {
		assertFalse(FramePacing.isReached(7, 6, 6));
		assertTrue(FramePacing.isReached(7, 6, 7));
		// Whatever is done has been there, even if the card kept that to itself
		assertTrue(FramePacing.isReached(7, 7, 6));
	}

	@Test
	void theNumbersMayWrapAround() {
		assertTrue(FramePacing.mayStart(Integer.MIN_VALUE, Integer.MAX_VALUE, 1));
		assertFalse(FramePacing.mayStart(Integer.MIN_VALUE + 1, Integer.MAX_VALUE, 1));
		assertTrue(FramePacing.isReached(Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE));
		assertFalse(FramePacing.isReached(Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE));
	}

	/** The processor needs 10 of the card's 11 ms on average, but sometimes 6 and sometimes 14. */
	@Test
	void anUnsteadyProcessorCostsNoFrames() {
		double one = unsteady(false);
		double rule = unsteady(true);
		assertTrue(one > 11.5, "one waiting: " + one);
		assertTrue(rule < 11.1, "with the rule: " + rule);
	}

	private static double unsteady(boolean rule) {
		var random = new Random(1);
		int frames = 20_000;
		var done = new double[frames];
		double free = 0;
		var lateness = new Lateness();
		long begun = System.nanoTime();
		for (int n = 0; n < frames; n++) {
			int before = n - 1 - lateness.waiting();
			double start = before >= 0 ? Math.max(free, done[before]) : free;
			free = start + 6 + 8 * random.nextDouble();
			boolean idle = n > 0 && done[n - 1] <= free;
			if (rule) {
				lateness.frame(idle, begun + (long) (free * 1_000_000));
			}
			done[n] = Math.max(free, n > 0 ? done[n - 1] : 0) + 11;
		}
		return done[frames - 1] / frames;
	}
}
