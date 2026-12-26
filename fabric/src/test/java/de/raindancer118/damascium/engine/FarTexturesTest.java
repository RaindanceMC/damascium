package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FarTexturesTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static void prefers(Block better, Block other, String texture) {
		var name = ResourceLocation.withDefaultNamespace("block/" + texture);
		assertTrue(FarTextures.stands(better.defaultBlockState(), null, name));
		assertTrue(FarTextures.stands(better.defaultBlockState(), other.defaultBlockState(), name), texture);
		assertFalse(FarTextures.stands(other.defaultBlockState(), better.defaultBlockState(), name), texture);
	}

	/** Otherwise the first of them that somebody meets would tell a shader pack where silverfish are. */
	@Test
	void theOneWithTheNameStandsForATexture() {
		prefers(Blocks.STONE, Blocks.INFESTED_STONE, "stone");
		prefers(Blocks.STONE, Blocks.STONE_SLAB, "stone");
		prefers(Blocks.OAK_PLANKS, Blocks.OAK_STAIRS, "oak_planks");
		prefers(Blocks.SNOW, Blocks.SNOW_BLOCK, "snow");
	}

	@Test
	void withoutOneItIsTheFirstBlock() {
		prefers(Blocks.OAK_LOG, Blocks.OAK_WOOD, "oak_log_top");
		prefers(Blocks.WATER, Blocks.BUBBLE_COLUMN, "water_still");
	}

	@Test
	void theOrderOfDiscoveryDoesNotMatter() {
		var texture = ResourceLocation.withDefaultNamespace("block/redstone_lamp_on");
		var on = Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true);
		var off = Blocks.REDSTONE_LAMP.defaultBlockState();
		assertTrue(FarTextures.stands(on, off, texture) != FarTextures.stands(off, on, texture));
		assertFalse(FarTextures.stands(on, on, texture));
	}
}
