package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Merged;
import java.io.IOException;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

class BlockKindsTest {
	private static final int SHAPE = BlockKinds.COLLIDES | BlockKinds.FULL_CUBE | BlockKinds.LARGE | BlockKinds.TALL;

	/** What Mixin leaves behind in a class when a mod lets players walk through walls. */
	private static class Asks {
		private void handler$phase(BlockGetter level, BlockPos pos, CollisionContext who, CallbackInfoReturnable<VoxelShape> cir) {}
	}

	private static class AsksNobody {
		private void handler$phase(CallbackInfoReturnable<VoxelShape> cir) {}
	}

	private static class Replaces {
		private VoxelShape modifyReturnValue$phase(VoxelShape own) {
			return own;
		}
	}

	/** Handlers do not have to say what they return. */
	@SuppressWarnings("rawtypes")
	private static class SaysNothing {
		private void handler$phase(CallbackInfoReturnable cir) {}
	}

	private static class Wraps {
		private VoxelShape wrap$phase(BlockGetter level, BlockPos pos) {
			return null;
		}
	}

	private static class Harmless {
		private void handler$cache(CallbackInfo ci) {}

		private void handler$light(CallbackInfoReturnable<Boolean> cir) {}

		public VoxelShape getShape(BlockGetter level, BlockPos pos, CollisionContext who) {
			return null;
		}
	}

	@Test
	void seesWhoElseDecidesAboutShapes() throws IOException {
		assertFalse(BlockKinds.areShapesChanged(Asks.class));
		assertTrue(BlockKinds.areShapesChanged(Merged.of(Asks.class)));
		assertTrue(BlockKinds.areShapesChanged(Merged.of(AsksNobody.class)));
		assertTrue(BlockKinds.areShapesChanged(Merged.of(Replaces.class)));
		assertTrue(BlockKinds.areShapesChanged(Merged.of(SaysNothing.class)));
		assertTrue(BlockKinds.areShapesChanged(Merged.of(Wraps.class)));
		assertFalse(BlockKinds.areShapesChanged(Merged.of(Harmless.class)));
		assertFalse(BlockKinds.areShapesChanged(BlockBehaviour.BlockStateBase.class));
		for (var type : new Class<?>[] {Block.class, BlockBehaviour.class, BlockState.class, CrossCollisionBlock.class, FenceBlock.class,
			FenceGateBlock.class, WallBlock.class}) {
			assertFalse(BlockKinds.areShapesChanged(type), type.getName());
		}
	}

	/** A shape another mod has a say in can be any shape, for air as well. */
	@Test
	void asksForEveryShapeThen() {
		for (var state : Chunks.ALL) {
			int asked = BlockKinds.compute(state, true);
			assertEquals(state.hasLargeCollisionShape() ? BlockKinds.COLLIDES | BlockKinds.LARGE : BlockKinds.COLLIDES, asked & SHAPE,
					state.toString());
			assertEquals(BlockKinds.compute(state, false) & ~SHAPE, asked & ~SHAPE, state.toString());
		}
	}

	@Test
	void knowsWhatARandomTickCanLeaveOut() {
		var random = new Random(23);
		int calm = 0, restless = 0;
		for (int round = 0; round < 60; round++) {
			for (var section : Chunks.random(random, 0, 0, random.nextDouble()).getSections()) {
				for (int i = 0; i < 400; i++) {
					int x = random.nextInt(16), y = random.nextInt(16), z = random.nextInt(16);
					if (i % 50 == 0) {
						section.setBlockState(x, y, z, Chunks.ALL.get(random.nextInt(Chunks.ALL.size())), false);
					}
					var state = section.getBlockState(x, y, z);
					boolean happens = state.isRandomlyTicking() || state.getFluidState().isRandomlyTicking();
					if (BlockKinds.ignoresRandomTicks(section, x, y, z)) {
						assertFalse(happens, state::toString);
						calm++;
					} else {
						// Palettes that are too large say nothing
						assertTrue(happens || section.getStates().data.palette().getSize() > 256, state::toString);
						restless++;
					}
				}
			}
		}
		assertTrue(calm > 10_000 && restless > 1000, calm + " and " + restless);
	}
}
