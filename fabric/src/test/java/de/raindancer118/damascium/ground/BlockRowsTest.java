package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.Test;

class BlockRowsTest {
	/** They write past the container, so nobody else may have the same numbers. */
	@Test
	void copiesDoNotChangeWithIt() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var air = Blocks.AIR.defaultBlockState();
		var stone = Blocks.STONE.defaultBlockState();
		var other = Blocks.DEEPSLATE.defaultBlockState();
		var section = new LevelChunkSection(
				new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, air, PalettedContainer.Strategy.SECTION_STATES), null);
		BlockRows.fillSquare(section, 0, 0, 0, 16, stone);
		var early = section.getStates().copy();
		BlockRows.fillSquare(section, 0, 5, 0, 16, stone);
		var late = section.getStates().copy();
		BlockRows.replace(section, 0, 16, stone, other);
		for (int i = 0; i < 4096; i++) {
			int x = i & 15;
			int y = i >> 8;
			int z = i >> 4 & 15;
			assertSame(y == 0 ? stone : air, early.get(x, y, z));
			assertSame(y == 0 || y == 5 ? stone : air, late.get(x, y, z));
			assertSame(y == 0 || y == 5 ? other : air, section.getBlockState(x, y, z));
		}
	}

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
			BlockRows.replace(storage.getRaw(), bits, from, to, old, id);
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
