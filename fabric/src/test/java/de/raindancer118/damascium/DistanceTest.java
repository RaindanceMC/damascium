package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DistanceTest {
	@Test
	void theSliderGoesFromMinecraftsLeastToFourTimesItsMost() {
		assertEquals(2, Distance.at(0));
		assertEquals(32, Distance.at(30));
		assertEquals(128, Distance.at(Distance.LAST));
		for (int place = 1; place <= Distance.LAST; place++) {
			assertTrue(Distance.at(place) > Distance.at(place - 1));
		}
	}

	@Test
	void everyDistanceHasAPlaceOnTheSlider() {
		for (int place = 0; place <= Distance.LAST; place++) {
			assertEquals(place, Distance.placeOf(Distance.at(place)));
		}
		// Written into the file by hand
		assertEquals(Distance.placeOf(40), Distance.placeOf(41));
	}

	/**
	 * The packet has one signed byte for it. Whatever a server reads there must not be smaller than what the player wants, unless it cannot
	 * be sent.
	 */
	@Test
	void everyDistanceArrives() {
		for (int distance = 2; distance <= Distance.MOST; distance++) {
			byte sent = (byte) Distance.toSend(distance);
			assertTrue(sent > 0);
			assertEquals(distance == 127 ? 128 : distance, Distance.received(sent));
		}
	}
}
