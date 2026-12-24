package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VignetteTest {
	@Test
	void whatIsLeftOutChangesNoColor() {
		float strength = 1;
		int ticks = 0;
		// How Minecraft lets it fade in full light
		while (Vignette.isSeen(new float[] {strength, strength, strength})) {
			strength -= strength * 0.01F;
			ticks++;
		}
		assertTrue(ticks < 20 * 35, "takes " + ticks + " ticks");
		assertEquals(0, Math.round(strength * 255), "with a source rounded to 8 bits");
		for (int color = 0; color < 256; color++) {
			assertEquals(color, Math.round(color / 255F * (1 - strength) * 255), "with a source that keeps its fraction");
		}
	}

	@Test
	void theBorderOfTheWorldStaysVisible() {
		assertTrue(Vignette.isSeen(new float[] {0, 0.01F, 0.01F, 1}));
		assertTrue(Vignette.isSeen(new float[] {0.002F, 0, 0, 1}));
		assertFalse(Vignette.isSeen(new float[] {0, 0, 0, 1}));
	}
}
