package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BlockShapesTest {
	private final BlockShapes shapes = new BlockShapes();

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private void expect(Substance substance, Block... blocks) {
		for (var block : blocks) {
			assertEquals(substance, shapes.substance(Block.getId(block.defaultBlockState())), block.toString());
		}
	}

	@Test
	void landscapes() {
		expect(Substance.SOLID, Blocks.STONE, Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.OAK_LOG, Blocks.DIRT_PATH, Blocks.FARMLAND,
				Blocks.LAVA,
				Blocks.CACTUS, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.MUD, Blocks.SOUL_SAND);
		expect(Substance.SOLID, Blocks.OAK_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.CHERRY_LEAVES, Blocks.MANGROVE_LEAVES);
		expect(Substance.CLEAR, Blocks.WATER, Blocks.ICE, Blocks.RED_STAINED_GLASS, Blocks.KELP, Blocks.SEAGRASS);
		expect(Substance.COVER, Blocks.SNOW, Blocks.WHITE_CARPET, Blocks.MOSS_CARPET);
		expect(Substance.NOTHING, Blocks.AIR, Blocks.CAVE_AIR, Blocks.BARRIER, Blocks.LIGHT, Blocks.SHORT_GRASS, Blocks.TALL_GRASS,
				Blocks.FERN,
				Blocks.POPPY, Blocks.TORCH, Blocks.GLASS, Blocks.OAK_FENCE, Blocks.RAIL, Blocks.VINE);
	}

	@Test
	void statesThatLookAlikeAreTheSame() {
		var stairs = Blocks.OAK_STAIRS.defaultBlockState();
		assertEquals(look(stairs), look(stairs.cycle(StairBlock.HALF).cycle(StairBlock.FACING)));
		var water = Blocks.WATER.defaultBlockState();
		assertEquals(look(water), look(water.setValue(LiquidBlock.LEVEL, 5)));
		assertEquals(look(water), look(Blocks.KELP.defaultBlockState()));
		assertEquals(look(water), look(Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true)));
		var snow = Blocks.SNOW.defaultBlockState();
		assertEquals(shapes.cover(Block.getId(snow)), shapes.cover(Block.getId(snow.setValue(SnowLayerBlock.LAYERS, 2))));
	}

	/** Nobody may ask a world for its height or its neighbours, because there is none. */
	@Test
	void everyBlockOfMinecraftHasAnAnswer() {
		for (var state : Block.BLOCK_STATE_REGISTRY) {
			shapes.substance(Block.getId(state));
			look(state);
		}
	}

	private int look(BlockState state) {
		return shapes.look(Block.getId(state));
	}
}
