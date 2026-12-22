package de.raindancer118.damascium.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.fabricmc.fabric.api.blockview.v2.FabricBlockView;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ViewTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static BlockEntity chest(BlockPos pos, Object data) {
		return new ChestBlockEntity(pos, Blocks.CHEST.defaultBlockState()) {
			public Object getRenderData() {
				return data;
			}
		};
	}

	@Test
	void onlyThoseWithSomethingToTellAreKept() {
		var talks = new BlockPos(1, 2, 3);
		var silent = new BlockPos(4, 5, 6);
		assertEquals(Map.of(talks, "blue"), View.ask(Map.of(talks, chest(talks, "blue"), silent, chest(silent, null))));
		assertTrue(View.ask(Map.of(silent, chest(silent, null))).isEmpty());
	}

	/** Chunks go by row, and coordinates may be negative. */
	@Test
	void modelsHearWhatWasTold() {
		@SuppressWarnings("unchecked")
		Map<BlockPos, Object>[] told = new Map[9];
		var here = new BlockPos(-17, 64, 40);
		var east = new BlockPos(-16, 64, 40);
		var south = new BlockPos(-17, 64, 48);
		told[4] = Map.of(here, "here");
		told[5] = Map.of(east, "east");
		told[7] = Map.of(south, "south");
		var view = new Blind(-2, 4, 2, told);
		assertEquals("here", view.getBlockEntityRenderData(here));
		assertEquals("east", view.getBlockEntityRenderData(east.mutable()));
		assertEquals("south", view.getBlockEntityRenderData(south));
		assertNull(view.getBlockEntityRenderData(here.above()));
		assertNull(view.getBlockEntityRenderData(here.north(16)));
		assertNull(view.getBlockEntityRenderData(here.east(48)));
		assertNull(new Blind(-2, 4, 2, null).getBlockEntityRenderData(here));
	}

	@Test
	void theApiFindsItsMethods() {
		assertTrue(View.ASKS);
		@SuppressWarnings("unchecked")
		Map<BlockPos, Object>[] told = new Map[9];
		told[4] = Map.of(BlockPos.ZERO, "here");
		var view = assertInstanceOf(FabricBlockView.class, new Blind(0, 0, 0, told));
		assertTrue(view.hasBiomes());
		assertEquals("here", view.getBlockEntityRenderData(BlockPos.ZERO));
	}

	private static final class Blind extends View {
		Blind(int x, int y, int z, Map<BlockPos, Object>[] told) {
			super(null, x, y, z, null, told);
		}

		@Override
		public float getShade(Direction side, boolean shade) {
			throw new UnsupportedOperationException();
		}

		@Override
		public LevelLightEngine getLightEngine() {
			throw new UnsupportedOperationException();
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver color) {
			throw new UnsupportedOperationException();
		}

		/** Not on a worker. */
		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			throw new UnsupportedOperationException();
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			throw new UnsupportedOperationException();
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			throw new UnsupportedOperationException();
		}

		@Override
		public int getHeight() {
			return 384;
		}

		@Override
		public int getMinBuildHeight() {
			return -64;
		}
	}
}
