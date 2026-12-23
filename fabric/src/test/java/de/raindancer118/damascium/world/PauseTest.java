package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PauseTest {
	/** @param all whether the search of this tick would see everything */
	private static String run(Pause pause, String all) {
		var ran = new StringBuilder();
		for (char seesAll : all.toCharArray()) {
			boolean runs = pause.begin();
			ran.append(runs ? 'x' : '.');
			// A search that rests sees the end of an empty list
			pause.end(!runs || seesAll == 'y');
		}
		return ran.toString();
	}

	@Test
	void restsOnlyAfterItHasSeenEverything() {
		assertEquals("x....x....x", run(new Pause(), "yyyyyyyyyyy"));
		assertEquals("xxxx....xx", run(new Pause(), "nnnynnnnnn"));
	}
}
