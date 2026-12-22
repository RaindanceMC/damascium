package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class LiquidsTest {
	private static final BlockPos MIDDLE = new BlockPos(5, 5, 5);

	/** A place with only the blocks around the middle. */
	private record Place(Map<BlockPos, BlockState> blocks) implements BlockAndTintGetter {
		@Override
		public BlockState getBlockState(BlockPos pos) {
			return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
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
		public float getShade(Direction direction, boolean shaded) {
			return 1;
		}

		@Override
		public LevelLightEngine getLightEngine() {
			return null;
		}

		@Override
		public int getBrightness(LightLayer layer, BlockPos pos) {
			return 15;
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			return 0x3F76E4;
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

	/** Without textures loaded, Minecraft's renderer fails as soon as it draws any side. */
	private static boolean minecraftDrawsNothing(Place place) {
		try {
			new LiquidBlockRenderer().tesselate(place, MIDDLE, (VertexConsumer) null, place.getBlockState(MIDDLE), place.getFluidState(MIDDLE));
			return true;
		} catch (NullPointerException draws) {
			return false;
		}
	}

	private static byte kind(BlockState state) {
		return Liquids.kind(state, Cover.isFull(Cover.of(state)));
	}

	private static byte kind(Place place, Direction side) {
		return kind(place.getBlockState(MIDDLE.relative(side)));
	}

	@Test
	void hiddenLiquidsDrawNothingInMinecraftEither() {
		var water = Blocks.WATER.defaultBlockState();
		var pool = List.of(water, water, water, water, water.setValue(LiquidBlock.LEVEL, 3), water.setValue(LiquidBlock.LEVEL, 8), Blocks.LAVA.defaultBlockState(), Blocks.STONE.defaultBlockState(),
			Blocks.STONE.defaultBlockState(), Blocks.SAND.defaultBlockState(), Blocks.KELP_PLANT.defaultBlockState(), Blocks.SEAGRASS.defaultBlockState(), Blocks.GLASS.defaultBlockState(),
			Blocks.ICE.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), Blocks.AIR.defaultBlockState(),
			Blocks.STONE_SLAB.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP).setValue(BlockStateProperties.WATERLOGGED, true),
			Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE), Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
		var liquids = pool.stream().filter(state -> !state.getFluidState().isEmpty()).toList();
		var random = new Random(118);
		int hidden = 0;
		int nothing = 0;
		for (int i = 0; i < 200_000; i++) {
			var blocks = new HashMap<BlockPos, BlockState>();
			for (int x = -1; x <= 1; x++) {
				for (int y = -1; y <= 1; y++) {
					for (int z = -1; z <= 1; z++) {
						blocks.put(MIDDLE.offset(x, y, z), pool.get(random.nextInt(random.nextBoolean() ? 9 : pool.size())));
					}
				}
			}
			blocks.put(MIDDLE, liquids.get(random.nextInt(liquids.size())));
			var place = new Place(blocks);
			boolean ours = Liquids.hidden(kind(place.getBlockState(MIDDLE)), kind(place, Direction.DOWN), kind(place, Direction.UP), kind(place, Direction.NORTH),
				kind(place, Direction.SOUTH), kind(place, Direction.WEST), kind(place, Direction.EAST));
			boolean minecrafts = minecraftDrawsNothing(place);
			assertTrue(!ours || minecrafts, () -> "left out although it shows: " + blocks);
			hidden += ours ? 1 : 0;
			nothing += minecrafts ? 1 : 0;
		}
		assertTrue(hidden > 1000, "never says so: " + hidden);
		System.out.println(hidden + " of " + nothing + " liquids without a visible side are left out");
	}

	@Test
	void everyFullBlockCloses() {
		var water = Blocks.WATER.defaultBlockState();
		byte wet = kind(water);
		int full = 0;
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			byte kind = kind(state);
			if (!Liquids.hidden(wet, kind, wet, kind, kind, kind, kind)) {
				continue;
			}
			var blocks = new HashMap<BlockPos, BlockState>();
			for (var side : Direction.values()) {
				blocks.put(MIDDLE.relative(side), state);
			}
			blocks.put(MIDDLE.above(), water);
			blocks.put(MIDDLE, water);
			assertTrue(minecraftDrawsNothing(new Place(blocks)), () -> "does not close: " + state);
			full++;
		}
		assertTrue(full > 1000, "too few: " + full);
	}

	@Test
	void openWaterIsNeverHidden() {
		byte water = kind(Blocks.WATER.defaultBlockState());
		byte air = kind(Blocks.AIR.defaultBlockState());
		byte stone = kind(Blocks.STONE.defaultBlockState());
		byte lava = kind(Blocks.LAVA.defaultBlockState());
		assertTrue(Liquids.hidden(water, stone, water, stone, stone, water, water));
		assertEquals(false, Liquids.hidden(water, water, air, water, water, water, water));
		assertEquals(false, Liquids.hidden(water, water, stone, water, water, water, water), "Minecraft draws the top below a block");
		assertEquals(false, Liquids.hidden(water, water, water, lava, water, water, water));
		assertEquals(false, Liquids.hidden(stone, stone, stone, stone, stone, stone, stone));
	}
}
