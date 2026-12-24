package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SectionPackingTest {
	@Test
	void givesTheSameNumbers() {
		var random = new Random(14);
		for (int round = 0; round < 2000; round++) {
			var numbers = new int[1 + random.nextInt(4096)];
			int most = 1 << random.nextInt(15);
			for (int i = 0; i < numbers.length; i++) {
				numbers[i] = i > 0 && random.nextBoolean() ? numbers[i - 1] : random.nextInt(most);
			}
			var order = new HashMap<Integer, Integer>();
			var expected = numbers.clone();
			for (int i = 0; i < expected.length; i++) {
				expected[i] = order.computeIfAbsent(expected[i], number -> order.size());
			}
			var again = new HashMap<Integer, Integer>();
			SectionPacking.renumber(numbers, number -> again.computeIfAbsent(number, key -> again.size()));
			assertArrayEquals(expected, numbers);
			assertEquals(order, again);
		}
	}
}
