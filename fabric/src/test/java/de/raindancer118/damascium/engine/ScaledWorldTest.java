package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ScaledWorldTest {
	@Test
	void takesAShareOfTheWindow() {
		assertEquals(1248, ScaledWorld.size(1920, 65));
		assertEquals(702, ScaledWorld.size(1080, 65));
		assertEquals(427, ScaledWorld.size(853, 50));
	}

	@Test
	void neverIsEmpty() {
		assertEquals(1, ScaledWorld.size(1, 50));
		assertEquals(1, ScaledWorld.size(0, 50));
	}
}
