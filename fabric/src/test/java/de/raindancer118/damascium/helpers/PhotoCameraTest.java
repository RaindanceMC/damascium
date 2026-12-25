package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PhotoCameraTest {
	@Test
	void theDayBeginsAtSix() {
		assertEquals(6 * 60, PhotoCamera.minutesOf(0));
		assertEquals(12 * 60, PhotoCamera.minutesOf(6000));
		assertEquals(0, PhotoCamera.minutesOf(18_000));
		assertEquals(6 * 60, PhotoCamera.minutesOf(5 * 24_000));
		assertEquals(6 * 60 - 1, PhotoCamera.minutesOf(-10));
	}

	@Test
	void everyMinuteCanBeChosen() {
		for (int minute = 0; minute < 24 * 60; minute++) {
			assertEquals(minute, PhotoCamera.minutesOf(PhotoCamera.ticksOf(minute)));
		}
	}
}
