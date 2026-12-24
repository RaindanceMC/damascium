package de.raindancer118.damascium.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What WallBlockMixin relies on: the state with the same number has the same shape in every wall. */
class WallsTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void allWallsHaveTheSameShapes() {
		var first = Blocks.COBBLESTONE_WALL.getStateDefinition().getPossibleStates();
		int walls = 0;
		for (var block : BuiltInRegistries.BLOCK) {
			if (block instanceof WallBlock) {
				walls++;
				var states = block.getStateDefinition().getPossibleStates();
				assertEquals(first.size(), states.size());
				for (int i = 0; i < states.size(); i++) {
					assertEquals(first.get(i).getValues(), states.get(i).getValues());
					assertEquals(first.get(i).getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs(),
							states.get(i).getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs());
					assertEquals(
							first.get(i).getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()).toAabbs(),
							states.get(i).getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()).toAabbs());
				}
			}
		}
		assertTrue(walls >= 25);
	}
}
