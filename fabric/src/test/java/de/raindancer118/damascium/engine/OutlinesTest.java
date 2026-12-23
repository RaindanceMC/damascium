package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Lemma 27. */
class OutlinesTest {
	private static final int MAIN = 1;
	private static final int LAYER = 7;

	@BeforeEach
	void begin() {
		Outlines.asked();
	}

	@Test
	void isEmptyFromClearingToTheFirstTouch() {
		assertFalse(Outlines.isEmpty(LAYER));
		Outlines.bound(LAYER);
		Outlines.cleared(LAYER);
		Outlines.bound(0);
		Outlines.bound(MAIN);
		assertTrue(Outlines.isEmpty(LAYER));
		Outlines.bound(LAYER);
		assertFalse(Outlines.isEmpty(LAYER));
		Outlines.bound(MAIN);
		assertFalse(Outlines.isEmpty(LAYER));
		Outlines.cleared(LAYER);
		assertTrue(Outlines.isEmpty(LAYER));
	}

	@Test
	void whoeverAsksForItMayDrawIntoIt() {
		Outlines.cleared(LAYER);
		Outlines.asked();
		assertFalse(Outlines.isEmpty(LAYER));
	}

	/** After the window has changed its size. */
	@Test
	void anotherLayerIsNotEmpty() {
		Outlines.cleared(LAYER);
		assertFalse(Outlines.isEmpty(LAYER + 1));
	}
}
