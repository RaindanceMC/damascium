package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LatenessTest {
	private static final long MILLI = 1_000_000;

	private final Lateness lateness = new Lateness();
	/** What a frame takes. */
	private long length = 2 * MILLI;
	private long now = System.nanoTime() + 5_000 * MILLI;

	private void frame(boolean idle) {
		now += length;
		lateness.frame(idle, now);
	}

	private void late(int times) {
		for (int i = 0; i < times; i++) {
			frame(true);
		}
	}

	private void inTime(int times) {
		for (int i = 0; i < times; i++) {
			frame(false);
		}
	}

	/** @return how many milliseconds it lasts */
	private long relief() {
		long begun = now;
		while (lateness.waiting() == 2) {
			frame(false);
		}
		return (now - begun) / MILLI;
	}

	@Test
	void oneLateFrameChangesNothing() {
		for (int i = 0; i < 100; i++) {
			late(1);
			assertEquals(1, lateness.waiting());
			inTime(16);
		}
	}

	/** Counted in frames it would last many seconds with a shader pack. */
	@Test
	void aHiccupIsOverSoonHoweverLongFramesAre() {
		for (long millis : new long[] {1, 2, 10, 20}) {
			length = millis * MILLI;
			late(3);
			assertEquals(100, relief(), "frames of " + millis + " ms");
			inTime((int) (1200 / millis));
		}
	}

	@Test
	void whatComesBackLastsLonger() {
		long before = 0;
		for (int i = 0; i < 8; i++) {
			late(3);
			long lasted = relief();
			assertTrue(lasted > before || lasted == 1600, before + ", then " + lasted);
			before = lasted;
		}
		assertEquals(1600, before);
	}

	@Test
	void aCalmSecondForgetsIt() {
		for (int i = 0; i < 5; i++) {
			late(3);
			relief();
		}
		inTime(600);
		late(3);
		assertEquals(100, relief());
	}

	/** Then waiting would only cost frames. */
	@Test
	void aSlowProcessorKeepsIt() {
		late(3);
		for (int i = 0; i < 10_000; i++) {
			frame(true);
			assertEquals(2, lateness.waiting());
		}
	}
}
