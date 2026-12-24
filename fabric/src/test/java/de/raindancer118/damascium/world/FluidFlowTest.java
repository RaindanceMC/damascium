package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import java.util.stream.StreamSupport;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FluidFlowTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Every block next to what fluids mostly meet, on every side. */
	@Test
	void seesTheSameWallsAsMinecraft() {
		var usual = List.of(Blocks.AIR, Blocks.WATER, Blocks.LAVA, Blocks.STONE, Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.DIRT_PATH,
				Blocks.CHEST, Blocks.SHORT_GRASS, Blocks.PISTON);
		var states = StreamSupport.stream(Block.BLOCK_STATE_REGISTRY.spliterator(), false).toList();
		for (var block : usual) {
			for (var state : states) {
				compare(block.defaultBlockState(), state);
				compare(state, block.defaultBlockState());
			}
		}
	}

	@Test
	void doesNotNeedMinecraftForWhatFillsTheWorld() {
		var plain = List.of(Blocks.AIR, Blocks.CAVE_AIR, Blocks.WATER, Blocks.LAVA, Blocks.STONE, Blocks.DEEPSLATE, Blocks.DIRT,
				Blocks.GRAVEL, Blocks.SHORT_GRASS, Blocks.SEAGRASS, Blocks.OAK_LEAVES);
		for (var one : plain) {
			for (var other : plain) {
				var way = FluidFlow.compareShapes(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, one.defaultBlockState(), BlockPos.ZERO.above(),
						other.defaultBlockState());
				assertNotEquals(FluidFlow.Passage.UNKNOWN, way, () -> one + " and " + other);
			}
		}
	}

	private static void compare(BlockState here, BlockState there) {
		var from = BlockPos.ZERO;
		for (var direction : Direction.values()) {
			var to = from.relative(direction);
			var way = FluidFlow.compareShapes(EmptyBlockGetter.INSTANCE, from, here, to, there);
			if (way == FluidFlow.Passage.UNKNOWN) {
				continue;
			}
			boolean wall = Shapes.mergedFaceOccludes(here.getCollisionShape(EmptyBlockGetter.INSTANCE, from),
					there.getCollisionShape(EmptyBlockGetter.INSTANCE, to), direction);
			assertEquals(wall ? FluidFlow.Passage.WALL : FluidFlow.Passage.OPEN, way, () -> here + " to " + there + " " + direction);
		}
	}
}
