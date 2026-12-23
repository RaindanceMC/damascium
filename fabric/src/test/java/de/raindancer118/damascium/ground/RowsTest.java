package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.util.SimpleBitStorage;
import org.junit.jupiter.api.Test;

class RowsTest {
	@Test
	void replacesLikeOneByOne() {
		var random = new Random(118);
		int replaced = 0;
		for (int round = 0; round < 4000; round++) {
			int bits = 1 + round % 15;
			// Few kinds of blocks, so that there is something to find
			int kinds = Math.min(1 << bits, 2 + random.nextInt(6));
			int offset = random.nextInt((1 << bits) - kinds + 1);
			var numbers = new int[4096];
			for (int i = 0; i < numbers.length; i++) {
				numbers[i] = offset + random.nextInt(kinds);
			}
			int from = random.nextInt(16) << 8;
			int to = from + (1 + random.nextInt(16 - (from >> 8)) << 8);
			int old = offset + random.nextInt(kinds);
			int id = random.nextInt(1 << bits);
			var storage = new SimpleBitStorage(bits, 4096, numbers);
			Rows.replace(storage.getRaw(), bits, from, to, old, id);
			for (int i = from; i < to; i++) {
				if (numbers[i] == old) {
					numbers[i] = id;
					replaced++;
				}
			}
			var actual = new int[4096];
			storage.unpack(actual);
			assertArrayEquals(numbers, actual);
			assertArrayEquals(new SimpleBitStorage(bits, 4096, numbers).getRaw(), storage.getRaw());
		}
		assertTrue(replaced > 1_000_000);
	}
}
