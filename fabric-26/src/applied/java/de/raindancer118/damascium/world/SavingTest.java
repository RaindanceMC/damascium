package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import de.raindancer118.damascium.Lately;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Sections are saved and counted as they are, with our mixins in Minecraft. */
class SavingTest {
	private static Strategy<BlockState> blocks;

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		blocks = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);
	}

	private static PalettedContainer<BlockState> random(Random random, int kinds) {
		int all = Block.BLOCK_STATE_REGISTRY.size();
		var some = new BlockState[kinds];
		for (int i = 0; i < kinds; i++) {
			some[i] = Block.BLOCK_STATE_REGISTRY.byId(random.nextInt(all));
		}
		var container = new PalettedContainer<>(some[0], blocks);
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
			var packed = container.pack(blocks);
			assertEquals(palette, packed.paletteEntries());
			int bits = palette.size() == 1 ? 0 : Math.max(4, Mth.ceillog2(palette.size()));
			assertEquals(bits, packed.bitsPerEntry());
			assertEquals(bits != 0, packed.storage().isPresent());
			if (bits != 0) {
				assertArrayEquals(new SimpleBitStorage(bits, cells.length, cells).getRaw(), packed.storage().get().toArray());
			}
			var read = PalettedContainer.unpack(blocks, container.pack(blocks)).getOrThrow();
			for (int i = 0; i < cells.length; i++) {
				assertEquals(palette.get(cells[i]), read.get(i & 15, i >> 8, i >> 4 & 15));
			}

			var found = new HashMap<BlockState, Integer>();
			SectionPacking.count(container, (state, count) -> found.merge(state, count, Integer::sum));
			assertEquals(expected, found);

			// Counts anew when it is made
			var section = new LevelChunkSection(container, null);
			int full = 0, ticking = 0, wet = 0, fluids = 0;
			for (int number : cells) {
				var state = palette.get(number);
				var fluid = state.getFluidState();
				full += state.isAir() ? 0 : 1;
				ticking += !state.isAir() && state.isRandomlyTicking() ? 1 : 0;
				wet += fluid.isEmpty() ? 0 : 1;
				fluids += !fluid.isEmpty() && fluid.isRandomlyTicking() ? 1 : 0;
			}
			assertEquals(full == 0, section.hasOnlyAir());
			assertEquals(wet > 0, Lately.hasFluid(section));
			assertEquals(ticking > 0, section.isRandomlyTickingBlocks());
			assertEquals(fluids > 0, section.isRandomlyTickingFluids());
		}
	}
}
