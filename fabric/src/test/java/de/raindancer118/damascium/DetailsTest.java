package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Details.Motion;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DetailsTest {
	@TempDir
	Path folder;

	@Test
	void everyMovingTextureBelongsToOneSwitch() {
		Map.of("block/water_still", Motion.WATER, "block/lava_flow", Motion.LAVA, "block/fire_0", Motion.FIRE, "block/soul_fire_1",
				Motion.FIRE, "block/campfire_fire", Motion.FIRE, "block/nether_portal", Motion.PORTAL,
				"block/calibrated_sculk_sensor_amethyst", Motion.SCULK, "block/magma", Motion.BLOCK, "particle/vibration", Motion.OTHER,
				"block/fire_coral", Motion.BLOCK).forEach((sprite, motion) -> assertEquals(motion, Motion.of(sprite), sprite));
	}

	@Test
	void oneSwitchStopsAllOfThem() {
		var settings = new Settings(folder.resolve("none.properties"));
		settings.movingLava = false;
		assertFalse(Motion.LAVA.isOn(settings));
		assertTrue(Motion.WATER.isOn(settings));
		settings.animations = false;
		for (var motion : Motion.values()) {
			assertFalse(motion.isOn(settings), motion.name());
		}
	}

	@Test
	void theFogBeginsWhereMinecraftLetsIt() {
		assertEquals(28, Details.usualFogStart(32));
		assertEquals(115.2F, Details.usualFogStart(128), 1e-4F);
		assertEquals(960, Details.usualFogStart(1024));
	}
}
