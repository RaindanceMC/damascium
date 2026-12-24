package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

class RingsTest {
	@Test
	void everySquareComesOnceAndNearOnesFirst() {
		int last = 7;
		var rings = new Rings(-3, 11, last);
		var seen = new HashSet<Long>();
		int ring = 0;
		for (long tile = rings.next(); tile != Rings.END; tile = rings.next()) {
			assertTrue(seen.add(tile), "twice");
			int distance = Math.max(Math.abs(TileKey.x(tile) + 3), Math.abs(TileKey.z(tile) - 11));
			assertTrue(distance >= ring, "went back");
			ring = distance;
		}
		assertEquals((2 * last + 1) * (2 * last + 1), seen.size());
		assertEquals(last, ring);
	}

	@Test
	void zeroIsOnlyTheMiddle() {
		var rings = new Rings(5, -6, 0);
		assertEquals(TileKey.of(0, 5, -6), rings.next());
		assertEquals(Rings.END, rings.next());
		assertEquals(Rings.END, rings.next());
	}
}
