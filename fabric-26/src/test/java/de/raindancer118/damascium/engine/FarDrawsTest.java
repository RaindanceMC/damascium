package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Which sides of far terrain are drawn. See docs/PROOF.md, lemma 51. */
class FarDrawsTest {
	private static final float GRAZING = CameraPrecision.grazing(1 / 256F, 1080, 1.43F);

	private static boolean seesTop(float above, float away) {
		return seesTop(above, away, 0);
	}

	private static boolean seesTop(float above, float away, float tilt) {
		return (FarDraws.seen(away, above, 0, away + 16, above + 1, 16, GRAZING, tilt) >> FarFaces.UP & 1) != 0;
	}

	@Test
	void nearbyNobodySeesTheTopOfWhatIsAbove() {
		assertEquals(false, seesTop(0.5F, 32));
		assertEquals(true, seesTop(-0.5F, 32));
	}

	@Test
	void farAwayTheGraphicsCardMayStillTakeItForAFront() {
		assertEquals(true, seesTop(10, 2048));
		assertEquals(false, seesTop(200, 2048));
	}

	@Test
	void aPackMayTurnATopTowardsTheCamera() {
		assertEquals(true, seesTop(20, 256, 0.1F));
		assertEquals(false, seesTop(40, 256, 0.1F));
	}
}
