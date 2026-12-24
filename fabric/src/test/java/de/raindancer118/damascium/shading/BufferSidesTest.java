package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class BufferSidesTest {
	private static final int BUFFERS = 16;

	/** Every program sees exactly what the ones before it have drawn, in the order that Iris swaps the textures. */
	@Test
	void everyoneReadsTheNewestPicture() {
		var random = new Random(118);
		for (int round = 0; round < 2000; round++) {
			var second = new boolean[BUFFERS];
			// Iris: a buffer is in here if its second texture is the current one
			Set<Integer> flipped = new HashSet<>();
			Set<Integer> both = new HashSet<>();
			for (int pass = 0; pass < 3; pass++) {
				var sides = new BufferSides(second, both::add);
				Set<Integer> atLeastOnce = new HashSet<>();
				var ahead = flips(random);
				sides.start(ahead);
				ahead.forEach((buffer, flip) -> {
					if (flip) {
						swap(flipped, buffer);
					}
				});
				for (int program = random.nextInt(6); program > 0; program--) {
					int[] drawn = random.ints(0, BUFFERS).distinct().limit(random.nextInt(5)).toArray();
					var flips = flips(random);
					var read = sides.read();
					var written = sides.written(drawn);
					for (int buffer = 0; buffer < BUFFERS; buffer++) {
						int current = buffer;
						assertEquals(flipped.contains(buffer), read[buffer]);
						assertEquals(Arrays.stream(drawn).anyMatch(one -> one == current) != flipped.contains(buffer), written[buffer]);
						assertEquals(atLeastOnce.contains(buffer), sides.touched()[buffer]);
					}
					sides.after(drawn, flips);
					for (int buffer : drawn) {
						if (flips.getOrDefault(buffer, true)) {
							swap(flipped, buffer);
							atLeastOnce.add(buffer);
						}
					}
					flips.forEach((buffer, flip) -> {
						if (flip) {
							swap(flipped, buffer);
							atLeastOnce.add(buffer);
						}
					});
				}
			}
			for (int buffer = 0; buffer < BUFFERS; buffer++) {
				assertEquals(flipped.contains(buffer), second[buffer]);
			}
			assertEquals(true, both.containsAll(flipped), "a buffer with only one texture was swapped");
		}
	}

	private static Map<Integer, Boolean> flips(Random random) {
		var flips = new TreeMap<Integer, Boolean>();
		for (int i = random.nextInt(4) - 1; i > 0; i--) {
			flips.put(random.nextInt(BUFFERS), random.nextBoolean());
		}
		return flips;
	}

	private static void swap(Set<Integer> flipped, int buffer) {
		if (!flipped.remove(buffer)) {
			flipped.add(buffer);
		}
	}
}
