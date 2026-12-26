package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The memory must not fill up while the game is paused. */
class BacklogTest {
	private final Backlog backlog = new Backlog();

	@Test
	void whilePausedOnlySoManyComeOnTop() {
		assertFalse(backlog.isFull(false, 7000));
		assertFalse(backlog.isFull(true, 7000 + Backlog.MOST));
		assertTrue(backlog.isFull(true, 7001 + Backlog.MOST));
	}

	@Test
	void theyGoAwayAgainWhenTheGameGoesOn() {
		assertFalse(backlog.isFull(false, 100));
		assertTrue(backlog.isFull(true, 9000));
		assertFalse(backlog.isFull(false, 9000));
		assertFalse(backlog.isFull(true, 9000));
	}
}
