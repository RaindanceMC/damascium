package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class MoodTest {
	/** A photo is taken between two pictures for the window, where there are no numbers yet. */
	@Test
	void hasNoPartsWithoutNumbers() throws ReflectiveOperationException {
		var parts = Mood.class.getDeclaredField("parts");
		parts.setAccessible(true);
		parts.setInt(Mood.now(), Mood.AIR | Mood.SWAY);
		Mood.endFrame();
		assertNull(Mood.numbers());
		assertEquals(0, Mood.now().parts());
	}
}
