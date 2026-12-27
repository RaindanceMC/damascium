package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The colour of water stands with its textures, that of its block is only for the pieces that splash around. */
class LiquidTintTest {
	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void liquidsHaveTheColorOfTheirTextures() {
		var plain = new FluidModel(ChunkSectionLayer.SOLID, null, null, null, null);
		var tinted = new FluidModel(ChunkSectionLayer.TRANSLUCENT, null, null, null, BlockTintSources.constant(0xFF123456));
		var models = new BlockModels(null, new FluidStateModelSet(Map.of(Fluids.WATER, tinted), plain), BlockColors.createDefault(), true);
		assertEquals(0xFF123456, models.tints(Blocks.WATER.defaultBlockState()).at(0, null, null));
		assertEquals(0xFF123456, models.plainTint(Blocks.WATER.defaultBlockState(), 0));
		assertEquals(-1, models.tints(Blocks.LAVA.defaultBlockState()).at(0, null, null));
	}
}
