package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PackedBlocksTest {
	private static final int BASE = 700;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static PalettedContainer<BlockState> section(Random random, int kinds) {
		var all = new ArrayList<BlockState>();
		Block.BLOCK_STATE_REGISTRY.forEach(all::add);
		var few = new BlockState[kinds];
		for (int i = 0; i < kinds; i++) {
			few[i] = all.get(random.nextInt(all.size()));
		}
		var section = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, few[0], PalettedContainer.Strategy.SECTION_STATES);
		for (int i = 0; kinds > 1 && i < 4096; i++) {
			section.set(i & 15, i >> 8, i >> 4 & 15, few[random.nextInt(kinds)]);
		}
		return section;
	}

	private static BlockState at(PalettedContainer<BlockState> section, int index) {
		return section.get(index & 15, index >> 8, index >> 4 & 15);
	}

	/** Lists of all sizes, from a single block to so many that Minecraft falls back on the numbers of the whole game. */
	@Test
	void readsWhatMinecraftReads() {
		var random = new Random(3);
		for (int kinds : new int[] {1, 2, 3, 16, 17, 32, 33, 60, 100, 129, 256, 257, 2000}) {
			var section = section(random, kinds);
			var packed = PackedBlocks.copy(section);
			assertEquals(kinds == 1, packed.only != null);
			for (int i = 0; i < 4096; i++) {
				assertSame(at(section, i), packed.at(i), kinds + " kinds, block " + i);
			}
		}
	}

	@Test
	void readsRowsLikeSingleBlocks() {
		var random = new Random(4);
		for (int kinds : new int[] {2, 14, 30, 50, 120, 250}) {
			var packed = PackedBlocks.copy(section(random, kinds));
			long[] lanes = new long[BASE + 512];
			for (int i = 0; i < lanes.length; i++) {
				lanes[i] = (long) random.nextInt(2) << 42 | random.nextInt(2) << 21 | random.nextInt(2);
			}
			var numbers = new char[100];
			for (int run = 0; run < 2000; run++) {
				int count = 1 + random.nextInt(16);
				int index = random.nextInt(4097 - count);
				int at = random.nextInt(80);
				long found = packed.read(index, count, BASE, lanes, numbers, at);
				long expected = 0;
				for (int i = 0; i < count; i++) {
					assertEquals(BASE + packed.number(index + i), numbers[at + i]);
					expected |= lanes[numbers[at + i]] << i;
				}
				assertEquals(expected, found);
			}
		}
	}

	@Test
	void copiesStayAsTheyWere() {
		var random = new Random(5);
		var section = section(random, 10);
		var before = at(section, 77);
		var copy = PackedBlocks.copy(section);
		section.set(77 & 15, 77 >> 8, 77 >> 4 & 15,
				before == Blocks.TNT.defaultBlockState() ? Blocks.STONE.defaultBlockState() : Blocks.TNT.defaultBlockState());
		assertSame(before, copy.at(77));
	}
}
