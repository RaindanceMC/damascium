package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SmallWorldTest {
	@Test
	void takesAShareOfTheWindow() {
		assertEquals(1248, SmallWorld.size(1920, 65));
		assertEquals(702, SmallWorld.size(1080, 65));
		assertEquals(427, SmallWorld.size(853, 50));
	}

	@Test
	void neverIsEmpty() {
		assertEquals(1, SmallWorld.size(1, 50));
		assertEquals(1, SmallWorld.size(0, 50));
	}
}
