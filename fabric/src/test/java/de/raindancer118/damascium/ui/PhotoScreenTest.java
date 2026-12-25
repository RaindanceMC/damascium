package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PhotoScreenTest {
	@Test
	void picturesAreAtMost8K() {
		assertEquals(4, PhotoScreen.largest(1920, 1080));
		assertEquals(3, PhotoScreen.largest(2560, 1440));
		assertEquals(2, PhotoScreen.largest(3840, 2160));
		assertEquals(1, PhotoScreen.largest(7680, 4320));
	}

	@Test
	void smallWindowsAreNotEnlargedForever() {
		assertEquals(4, PhotoScreen.largest(320, 240));
	}

	@Test
	void hugeWindowsStillWork() {
		assertEquals(1, PhotoScreen.largest(15360, 8640));
	}
}
