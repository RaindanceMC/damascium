package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LyingItemsTest {
	@Test
	void aPileStandsOnItsLowestPiece() {
		assertEquals(0.5F / 16 / 2, LyingItems.halfHeight(1, 0.5F / 16), 1e-6F);
		// Minecraft moves the first of five down by two steps
		assertEquals(2 * 0.09375F * 0.5F + 0.5F / 16 / 2, LyingItems.halfHeight(5, 0.5F / 16), 1e-6F);
	}
}
