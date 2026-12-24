package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SupportType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SturdyFacesTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void everySideOfEveryStateIsWhatMinecraftSays() {
		int sturdy = 0;
		int states = 0;
		for (int round = 0; round < 2; round++) {
			for (var state : Block.BLOCK_STATE_REGISTRY) {
				int answers = SturdyFaces.of(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
				for (var side : Direction.values()) {
					for (var type : SupportType.values()) {
						boolean expected = type.isSupporting(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side);
						assertEquals(expected, (answers & SturdyFaces.bit(side, type)) != 0, () -> state + " " + side + " " + type);
						sturdy += expected ? 1 : 0;
					}
				}
				states++;
			}
			// The second round starts with nothing known, like the one when a world opens
			SturdyFaces.clear();
			ShapePool.clear();
		}
		assertTrue(states > 50_000 && sturdy > 100_000);
	}
}
