package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class ChunkArrivalTest {
	@Test
	void theSameSectionsHearOfIt() {
		for (int count = 1; count <= 128; count++) {
			var before = new TreeSet<Integer>();
			var now = new TreeSet<Integer>();
			int calls = 0;
			for (int index = 0; index < count; index++) {
				for (int side = -1; side <= 1; side++) {
					before.add(index + side);
					if (ChunkArrival.isEnough(index, count)) {
						now.add(index + side);
					}
				}
				calls += ChunkArrival.isEnough(index, count) ? 1 : 0;
			}
			assertEquals(before, now);
			assertTrue(calls <= count / 3 + 2, count + " " + calls);
		}
	}
}
