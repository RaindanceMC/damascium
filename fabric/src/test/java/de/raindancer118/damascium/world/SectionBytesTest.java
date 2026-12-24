package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.Random;
import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.Test;

class SectionBytesTest {
	@Test
	void remembersLikeAnyOtherMap() {
		var random = new Random(9);
		for (int round = 0; round < 60; round++) {
			var places = new SectionBytes();
			var expected = new Long2ByteOpenHashMap();
			int spread = 2 + random.nextInt(12), far = random.nextInt(3) * 1_800_000 - 1_800_000;
			for (int i = 0; i < 20_000; i++) {
				long section = SectionPos.asLong(far + random.nextInt(spread) - spread / 2, random.nextInt(28) - 6,
						random.nextInt(spread) - spread / 2 - far);
				switch (random.nextInt(5)) {
					case 0, 1 -> {
						byte value = (byte) (1 + random.nextInt(58));
						assertEquals(expected.put(section, value), places.put(section, value));
					}
					case 2 -> assertEquals(expected.remove(section), places.remove(section));
					default -> assertEquals(expected.get(section), places.get(section));
				}
				assertEquals(expected.size(), places.size());
			}
			assertEquals(expected, places);
			assertTrue(!places.isEmpty());
			for (long section : expected.keySet().toLongArray()) {
				assertEquals(expected.remove(section), places.remove(section));
			}
			assertTrue(places.isEmpty());
		}
	}
}
