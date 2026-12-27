package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import de.raindancer118.damascium.Distance;
import java.util.Optional;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class DistanceRangeTest {
	private final DistanceRange range = new DistanceRange();

	@Test
	void theSliderStopsAtEveryStep() {
		var stops = new TreeSet<Integer>();
		for (int i = 0; i <= 10000; i++) {
			stops.add(range.fromSliderValue(i / 10000.0));
		}
		var expected = new TreeSet<Integer>();
		for (int place = 0; place <= Distance.LAST; place++) {
			expected.add(Distance.at(place));
			assertEquals(Distance.at(place), range.fromSliderValue(range.toSliderValue(Distance.at(place))));
		}
		assertEquals(expected, stops);
	}

	/** Minecraft's own reader takes up to 32 of them, and what it wrote stays what it was. */
	@Test
	void theFileHasTheDistanceInIt() {
		for (int distance = 2; distance <= 128; distance++) {
			assertEquals(new JsonPrimitive(distance), range.codec().encodeStart(JsonOps.INSTANCE, distance).getOrThrow());
			assertEquals(distance, range.codec().parse(JsonOps.INSTANCE, new JsonPrimitive(distance)).getOrThrow());
			assertEquals(Optional.of(distance), range.validateValue(distance));
		}
		for (int distance : new int[] {-1, 1, 129}) {
			assertTrue(range.codec().parse(JsonOps.INSTANCE, new JsonPrimitive(distance)).isError());
			assertTrue(range.validateValue(distance).isEmpty());
		}
	}

	@Test
	void keysGoStepByStep() {
		int distance = 2;
		for (int place = 1; place <= Distance.LAST; place++) {
			assertEquals(distance, range.previous(range.next(distance).orElseThrow()).orElseThrow());
			distance = range.next(distance).orElseThrow();
			assertEquals(Distance.at(place), distance);
		}
		assertEquals(128, range.next(128).orElseThrow());
		assertEquals(2, range.previous(2).orElseThrow());
	}
}
