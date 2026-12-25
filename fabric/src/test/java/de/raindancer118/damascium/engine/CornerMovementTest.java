package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Lemma 8 of docs/PROOF.md. */
class CornerMovementTest {
	private static final float START = 0.25F;
	private static final float LEAST = 1F / 64;
	/** An answer is that many frames old. */
	private static final int LATE = 3;

	private final CornerMovement movement = new CornerMovement();

	/** How far something sways that starts at rest and gets wilder over some seconds. */
	private static float sway(int frame, float most) {
		return most * Math.min(1, frame / 600F) * (float) Math.abs(Math.sin(frame / 40.0));
	}

	/** Like the corners, that say nothing about short ways. */
	private void answer(float moved) {
		movement.take(moved > movement.reported() ? moved : 0, true);
	}

	@Test
	void growsBeforeAnythingGetsThere() {
		for (float most = 0.1F; most < 4; most += 0.1F) {
			movement.restart(false);
			for (int frame = LATE; frame < 3000; frame++) {
				assertTrue(sway(frame, most) <= movement.allowed(), "frame " + frame + " of " + most);
				answer(sway(frame - LATE, most));
			}
		}
	}

	private void answerUntilCalm(float moved) {
		for (int i = 0; i <= 2 * CornerMovement.CALM; i++) {
			answer(moved);
		}
	}

	@Test
	void settlesForWhatItSaw() {
		answer(0.02F);
		assertEquals(START, movement.allowed(), "nobody knows yet what else is there");
		answerUntilCalm(0.06F);
		assertEquals(0.09F, movement.allowed(), 1E-6F);
		answerUntilCalm(0.01F);
		assertEquals(0.09F, movement.allowed(), 1E-6F, "it may come back");
	}

	@Test
	void growsWithWhatItSees() {
		answerUntilCalm(0.06F);
		answer(0.08F);
		assertEquals(0.12F, movement.allowed(), 1E-6F);
		answer(0.13F);
		assertEquals(START, movement.allowed(), "farther than expected, so there may be more of that");
		answer(0.2F);
		assertEquals(0.3F, movement.allowed(), 1E-6F);
	}

	@Test
	void nobodyReportsTwice() {
		answer(0.06F);
		assertEquals(0.06F, movement.reported());
	}

	@Test
	void whatStandsStillNeedsNoRoom() {
		for (int i = 0; i < CornerMovement.CALM - 1; i++) {
			answer(0.001F);
			movement.take(0, false);
		}
		assertEquals(START, movement.allowed(), "too few answers");
		answer(0);
		assertEquals(LEAST, movement.allowed());
		answer(0.02F);
		assertEquals(START, movement.allowed(), "it can move after all");
	}

	@Test
	void anythingGoesIfThePackMakesItsOwnTriangles() {
		movement.restart(true);
		for (int i = 0; i < 2 * CornerMovement.CALM; i++) {
			movement.take(0, true);
		}
		assertTrue(movement.allowed() >= 1E6F);
	}
}
