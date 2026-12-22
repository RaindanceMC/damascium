package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Random;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.Test;

class PackingTest {
	private static final PalettedContainer.Strategy BLOCKS = PalettedContainer.Strategy.SECTION_STATES;

	private static PalettedContainer<BlockState> random(Random random, int kinds) {
		int all = Block.BLOCK_STATE_REGISTRY.size();
		var some = new BlockState[kinds];
		for (int i = 0; i < kinds; i++) {
			some[i] = Block.BLOCK_STATE_REGISTRY.byId(random.nextInt(all));
		}
		var container = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, some[0], BLOCKS);
		for (int i = kinds == 1 ? 0 : random.nextInt(6000); i > 0; i--) {
			container.getAndSetUnchecked(random.nextInt(16), random.nextInt(16), random.nextInt(16), some[random.nextInt(kinds)]);
		}
		return container;
	}

	@Test
	void packsAndCountsTheSame() {
		Chunks.HEIGHT.getHeight();
		var random = new Random(13);
		for (int round = 0; round < 600; round++) {
			var container = random(random, new int[] {1, 2, 5, 16, 17, 60, 250, 700}[round % 8]);
			var expected = container.pack(Block.BLOCK_STATE_REGISTRY, BLOCKS);
			var single = Packing.packSingle(container, Block.BLOCK_STATE_REGISTRY, BLOCKS);
			if (round % 8 == 0) {
				assertNotNull(single);
				assertEquals(expected.paletteEntries(), single.paletteEntries());
				assertEquals(expected.storage().isPresent(), single.storage().isPresent());
			} else if (expected.paletteEntries().size() > 1) {
				assertNull(single);
			}
			var counted = new HashMap<BlockState, Integer>();
			container.count((state, count) -> counted.merge(state, count, Integer::sum));
			var found = new HashMap<BlockState, Integer>();
			Packing.count(container, (state, count) -> found.merge(state, count, Integer::sum));
			assertEquals(counted, found);
		}
	}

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
			Packing.renumber(numbers, number -> again.computeIfAbsent(number, key -> again.size()));
			assertArrayEquals(expected, numbers);
			assertEquals(order, again);
		}
	}
}
