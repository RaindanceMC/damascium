package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CornerFeedbackTest {
	private static final float START = 0.25F;
	/** An answer is that many frames old. */
	private static final int LATE = 3;

	/** How far something sways that starts at rest and gets wilder over some seconds. */
	private static float sway(int frame, float most) {
		return most * Math.min(1, frame / 600F) * (float) Math.abs(Math.sin(frame / 40.0));
	}

	@Test
	void growsBeforeAnythingGetsThere() {
		for (float most = 0.1F; most < 4; most += 0.1F) {
			float allowed = START;
			for (int frame = LATE; frame < 3000; frame++) {
				assertTrue(sway(frame, most) <= allowed, "frame " + frame + " of " + most);
				allowed = CornerFeedback.allowed(allowed, sway(frame - LATE, most));
			}
		}
	}

	@Test
	void staysWhereItIsForLess() {
		assertEquals(START, CornerFeedback.allowed(START, 0));
		assertEquals(START, CornerFeedback.allowed(START, 0.16F));
		assertEquals(0.3F, CornerFeedback.allowed(START, 0.2F), 1E-6F);
	}
}
