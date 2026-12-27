package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Without tags, which only a world has, so there are no fluids and campfires in here. */
class SiteTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void knowsWhatComesFromWhere() {
		assertEquals(0, Site.of(Blocks.STONE.defaultBlockState()));
		assertEquals(0, Site.of(Blocks.AIR.defaultBlockState()));
		assertEquals(Site.LEAVES.bit, Site.of(Blocks.CHERRY_LEAVES.defaultBlockState()));
		assertEquals(Site.ORE.bit, Site.of(Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState()));
		// Nothing may point at it
		assertEquals(0, Site.of(Blocks.ANCIENT_DEBRIS.defaultBlockState()));
		assertEquals(Site.PORTAL.bit, Site.of(Blocks.NETHER_PORTAL.defaultBlockState()));
		assertEquals(Site.PORTAL.bit, Site.of(Blocks.END_PORTAL.defaultBlockState()));
		assertEquals(Site.FIRE.bit, Site.of(Blocks.FIRE.defaultBlockState()));
	}

	@Test
	void whatHangsOrShinesDependsOnTheState() {
		assertEquals(Site.LIGHT.bit, Site.of(Blocks.LANTERN.defaultBlockState()));
		assertEquals(Site.LIGHT.bit | Site.HANGING.bit, Site.of(Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true)));
		assertEquals(Site.LIGHT.bit, Site.of(Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true)));
		assertEquals(0, Site.of(Blocks.REDSTONE_LAMP.defaultBlockState()));
	}
}
