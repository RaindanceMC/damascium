package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Random;
import net.minecraft.world.level.block.state.BlockState;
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

	/** A palette that grows with every new block, compared with Minecraft's way to move them, one after the other. */
	@Test
	void movesBlocksIntoALargerPalette() {
		var random = new Random(15);
		for (int round = 0; round < 300; round++) {
			var from = Chunks.random(random, round, 0, random.nextDouble()).getSection(0).getStates();
			var data = from.data;
			int bits = Math.min(data.storage().getBits() + 1 + random.nextInt(5), 15);
			var fast = from.strategy.<BlockState>getConfiguration(from.registry, bits).createData(from.registry, from, 4096);
			var slow = from.strategy.<BlockState>getConfiguration(from.registry, bits).createData(from.registry, from, 4096);
			SectionPacking.copy(data.palette(), data.storage(), fast);
			for (int i = 0; i < 4096; i++) {
				slow.storage().set(i, slow.palette().idFor(data.palette().valueFor(data.storage().get(i))));
			}
			assertArrayEquals(slow.storage().getRaw(), fast.storage().getRaw());
			assertEquals(slow.palette().getSize(), fast.palette().getSize());
			for (int i = 0; i < Math.min(slow.palette().getSize(), 300); i++) {
				assertEquals(slow.palette().valueFor(i), fast.palette().valueFor(i));
			}
		}
	}
}
