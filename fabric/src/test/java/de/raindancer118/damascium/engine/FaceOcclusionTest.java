package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FaceOcclusionTest {
	private static final BlockPos HERE = new BlockPos(5, 5, 5);

	private record Pair(BlockState here, BlockState there) implements BlockGetter {
		@Override
		public BlockState getBlockState(BlockPos pos) {
			return pos.equals(HERE) ? here : there;
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return getBlockState(pos).getFluidState();
		}

		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public int getHeight() {
			return 16;
		}

		@Override
		public int getMinBuildHeight() {
			return 0;
		}
	}

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static boolean compare(BlockState here, BlockState there) {
		var pair = new Pair(here, there);
		boolean any = false;
		for (var side : Direction.values()) {
			boolean ours = FaceOcclusion.shows(here, FaceOcclusion.of(here), there, FaceOcclusion.of(there), side.ordinal(), pair, HERE,
					new BlockPos.MutableBlockPos());
			assertEquals(Block.shouldRenderFace(here, pair, HERE, side, HERE.relative(side)), ours,
					() -> here + " with " + there + " to the " + side);
			any |= ours;
		}
		return any;
	}

	@Test
	void agreesWithMinecraftForAnyPair() {
		var states = new ArrayList<BlockState>();
		Block.BLOCK_STATE_REGISTRY.forEach(states::add);
		var random = new Random(118);
		int hidden = 0;
		for (int i = 0; i < 300_000; i++) {
			hidden += compare(states.get(random.nextInt(states.size())), states.get(random.nextInt(states.size()))) ? 0 : 1;
		}
		assertTrue(hidden > 1000, "too few: " + hidden);
	}

	/** Every state next to what the world is made of, and next to itself. */
	@Test
	void agreesWithMinecraftForCommonNeighbours() {
		var common = new Block[] {Blocks.AIR, Blocks.STONE, Blocks.GRASS_BLOCK, Blocks.WATER, Blocks.OAK_LEAVES, Blocks.GLASS,
			Blocks.STONE_SLAB, Blocks.OAK_STAIRS, Blocks.SNOW, Blocks.SHORT_GRASS, Blocks.FARMLAND, Blocks.DIRT_PATH, Blocks.ICE,
			Blocks.POWDER_SNOW, Blocks.SHULKER_BOX, Blocks.MOVING_PISTON};
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			compare(state, state);
			for (var block : common) {
				compare(state, block.defaultBlockState());
				compare(block.defaultBlockState(), state);
			}
		}
	}

	@Test
	void fullBlocksAreKnown() {
		assertTrue(FaceOcclusion.isFull(FaceOcclusion.of(Blocks.STONE.defaultBlockState())));
		assertEquals(false, FaceOcclusion.isFull(FaceOcclusion.of(Blocks.GLASS.defaultBlockState())));
		assertEquals(false, FaceOcclusion.isFull(FaceOcclusion.of(Blocks.SHULKER_BOX.defaultBlockState())));
	}
}
