package de.raindancer118.damascium.looks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SignsTest {
	@BeforeAll
	static void prepare() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void dustShowsItsPowerIfItHasAny() {
		var dust = Blocks.REDSTONE_WIRE.defaultBlockState();
		assertTrue(Signs.of(dust).isEmpty());
		for (int power = 1; power <= 15; power++) {
			assertEquals(Integer.toString(power), Signs.of(dust.setValue(BlockStateProperties.POWER, power)).digits());
		}
	}

	@Test
	void arrowsPointWhereThingsGo() {
		for (var to : Direction.values()) {
			assertEquals(to, Signs.of(Blocks.DROPPER.defaultBlockState().setValue(BlockStateProperties.FACING, to)).arrow());
			assertEquals(to, Signs.of(Blocks.STICKY_PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, to)).arrow());
			assertEquals(to.getOpposite(), Signs.of(Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, to)).arrow());
		}
		var hopper = Blocks.HOPPER.defaultBlockState();
		assertEquals(Direction.DOWN, Signs.of(hopper).arrow());
		assertFalse(Signs.of(hopper).isActive());
		assertTrue(Signs.of(hopper.setValue(BlockStateProperties.ENABLED, false)).isActive());
	}

	@Test
	void repeatersNotesAndSensorsHaveNumbers() {
		assertEquals("4", Signs.of(Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.DELAY, 4)).digits());
		assertEquals("24", Signs.of(Blocks.NOTE_BLOCK.defaultBlockState().setValue(BlockStateProperties.NOTE, 24)).digits());
		var detector = Signs.of(Blocks.DAYLIGHT_DETECTOR.defaultBlockState().setValue(BlockStateProperties.POWER, 7));
		assertEquals("7", detector.digits());
		assertEquals(6, detector.height());
	}

	@Test
	void nothingIsWrittenOnOtherBlocks() {
		for (var block : BuiltInRegistries.BLOCK) {
			boolean isSigned = block.getStateDefinition().getPossibleStates().stream().anyMatch(state -> !Signs.of(state).isEmpty());
			if (isSigned) {
				var name = BuiltInRegistries.BLOCK.getKey(block).getPath();
				assertTrue(name.matches(
						"redstone_wire|repeater|observer|(sticky_)?piston|dispenser|dropper|hopper|note_block|daylight_detector|target"
								+ "|(light|heavy)_weighted_pressure_plate|(calibrated_)?sculk_sensor"),
						name);
			}
		}
	}

	/** Every arrow is seen from outside and stays on its side. */
	@Test
	void writingIsOnTheOutside() {
		var sprite = Sprites.sprite("plain");
		for (var to : Direction.values()) {
			var signs = Signs.of(Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, to));
			for (var side : Direction.values()) {
				var quads = new Dress.Quads();
				signs.write(quads, sprite);
				assertEquals(side.getAxis() == to.getAxis(), quads.at(side).isEmpty());
				for (var quad : quads.at(side)) {
					var one = Cards.corner(quad, 1).sub(Cards.corner(quad, 0));
					var other = Cards.corner(quad, 2).sub(Cards.corner(quad, 1));
					assertTrue(one.cross(other).dot(side.step()) > 0);
					assertTrue(Cards.middle(quad).sub(0.5F, 0.5F, 0.5F).dot(side.step()) > 0.5F);
				}
			}
		}
	}
}
