package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Random;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Sections are saved and counted as they are, with our mixins in Minecraft. */
class SavingTest {
	private static final PalettedContainer.Strategy BLOCKS = PalettedContainer.Strategy.SECTION_STATES;

	@BeforeAll
	static void minecraft() {
		Chunks.HEIGHT.getHeight();
	}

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
	void savesAndCountsWhatIsThere() {
		var random = new Random(13);
		for (int round = 0; round < 600; round++) {
			var container = random(random, new int[] {1, 2, 5, 16, 17, 60, 250, 700}[round % 8]);
			// States get their numbers in the order in which they come
			var palette = new ArrayList<BlockState>();
			var numbers = new HashMap<BlockState, Integer>();
			var expected = new HashMap<BlockState, Integer>();
			var cells = new int[4096];
			for (int i = 0; i < cells.length; i++) {
				var state = container.get(i & 15, i >> 8, i >> 4 & 15);
				if (!numbers.containsKey(state)) {
					numbers.put(state, palette.size());
					palette.add(state);
				}
				cells[i] = numbers.get(state);
				expected.merge(state, 1, Integer::sum);
			}
			var packed = container.pack(Block.BLOCK_STATE_REGISTRY, BLOCKS);
			assertEquals(palette, packed.paletteEntries());
			int bits = BLOCKS.calculateBitsForSerialization(Block.BLOCK_STATE_REGISTRY, palette.size());
			assertEquals(bits != 0, packed.storage().isPresent());
			if (bits != 0) {
				assertArrayEquals(new SimpleBitStorage(bits, cells.length, cells).getRaw(), packed.storage().get().toArray());
			}

			var found = new HashMap<BlockState, Integer>();
			SectionPacking.count(container, (state, count) -> found.merge(state, count, Integer::sum));
			assertEquals(expected, found);

			// Counts anew when it is made
			var section = new LevelChunkSection(container, null);
			int full = 0, ticking = 0, fluids = 0;
			for (int number : cells) {
				var state = palette.get(number);
				var fluid = state.getFluidState();
				full += state.isAir() ? 0 : 1;
				ticking += !state.isAir() && state.isRandomlyTicking() ? 1 : 0;
				fluids += !fluid.isEmpty() && fluid.isRandomlyTicking() ? 1 : 0;
			}
			assertEquals(full == 0, section.hasOnlyAir());
			assertEquals(ticking > 0, section.isRandomlyTickingBlocks());
			assertEquals(fluids > 0, section.isRandomlyTickingFluids());
		}
	}
}
