package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TagBitsTest {
	@Test
	void sayWhatASetSays() {
		var random = new Random(11);
		for (int round = 0; round < 2000; round++) {
			Set<Integer> tags = new HashSet<>();
			int most = 1 + random.nextInt(2000);
			for (int i = random.nextInt(30); i > 0; i--) {
				tags.add(1 + random.nextInt(most));
			}
			var marks = TagBits.of(tags.stream().mapToInt(Integer::intValue).toArray());
			for (int number = 1; number < 2200; number++) {
				assertEquals(tags.contains(number), TagBits.contains(marks, number));
			}
		}
		assertEquals(null, TagBits.of(new int[] {4, 0, 7}));
	}
}
