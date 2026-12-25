package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ReadoutsTest {
	private final Scoreboard board = new Scoreboard();
	private final Team red = board.addPlayerTeam("red");
	private final Team blue = board.addPlayerTeam("blue");

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private void show(Team.Visibility names) {
		board.getPlayerTeam("red").setNameTagVisibility(names);
	}

	/** Whoever hides behind a corner has no name above the head either. */
	@Test
	void namesAreOnlyForThoseWhoMayReadThem() {
		show(Team.Visibility.ALWAYS);
		assertTrue(Readouts.showsName(red, blue));
		show(Team.Visibility.NEVER);
		assertFalse(Readouts.showsName(red, red));
		show(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
		assertTrue(Readouts.showsName(red, red));
		assertFalse(Readouts.showsName(red, blue));
		show(Team.Visibility.HIDE_FOR_OWN_TEAM);
		assertFalse(Readouts.showsName(red, red));
		assertTrue(Readouts.showsName(red, blue));
	}

	@Test
	void withoutTeamsEverybodyIsKnown() {
		assertTrue(Readouts.showsName(null, red));
		show(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
		assertTrue(Readouts.showsName(red, null), "as Minecraft does it");
	}

	@Test
	void numbersAreShort() {
		assertEquals("9.5", Readouts.number(9.5F));
		assertEquals("10", Readouts.number(10));
	}

	@Test
	void silverfishStayHidden() {
		var deepslate = Blocks.INFESTED_DEEPSLATE.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
		assertEquals(Blocks.DEEPSLATE.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X),
				Readouts.asSeen(deepslate));
		assertEquals(Blocks.STONE.defaultBlockState(), Readouts.asSeen(Blocks.INFESTED_STONE.defaultBlockState()));
		assertEquals(Blocks.STONE.defaultBlockState(), Readouts.asSeen(Blocks.STONE.defaultBlockState()));
	}
}
