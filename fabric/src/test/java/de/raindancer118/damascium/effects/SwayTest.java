package de.raindancer118.damascium.effects;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SwayTest {
	private static final float NOW = 1000;
	/** Long enough for any lantern to come to rest. */
	private static final float LATER = NOW + 60;

	private final Here here = new Here(new Sites(Site::of));

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void look() {
		Wind.tick((long) NOW, 0, 0);
		here.x = 100;
		here.y = 70;
		here.z = -40;
	}

	@AfterEach
	void clear() {
		Movers.all().clear();
	}

	private static Moving hang(int x) {
		var lantern = new Sway.Lantern(new BlockPos(x, 70, -40), Blocks.LANTERN.defaultBlockState(), 1);
		lantern.since = NOW - 200;
		Movers.all().add(lantern);
		return lantern;
	}

	/** Otherwise they would swing until the player leaves the world. */
	@Test
	void allComeToRestOnceItIsOff() {
		var lantern = hang(103);
		assertFalse(lantern.isAtRest(LATER));
		Sway.stop();
		assertFalse(lantern.isAtRest(NOW), "not all at once");
		assertTrue(lantern.isAtRest(LATER));
		Sway.stop();
		assertTrue(lantern.isAtRest(LATER), "stops only once");
	}

	/** Whoever flies away does not find them among the places nearby any more. */
	@Test
	void thoseFarAwayComeToRest() {
		var near = hang(110);
		var far = hang(140);
		new Sway().tick(here);
		assertFalse(near.isAtRest(LATER));
		assertTrue(far.isAtRest(LATER));
	}
}
