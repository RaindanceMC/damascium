package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.effects.Living;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.server.level.ParticleStatus;
import org.junit.jupiter.api.Test;

class EffectTest {
	/** From little to much, as they stand in the settings. */
	private static void rises(String key, Object... values) {
		Effect last = null;
		for (var value : values) {
			var now = Effect.of(key, value);
			assertTrue(
					now.quality() >= Effect.UNCHANGED && now.quality() <= Effect.MAX_BARS && now.load() >= Effect.UNCHANGED
							&& now.load() <= Effect.MAX_BARS,
					key + " " + now);
			if (last != null) {
				assertTrue(now.quality() >= last.quality(), key + " " + last + " " + now);
				assertTrue(now.load() >= last.load(), key + " " + last + " " + now);
			}
			last = now;
		}
	}

	@Test
	void moreIsNeverWorseOrLighter() {
		var numbers = IntStream.rangeClosed(0, 33).boxed().toArray();
		for (var key : List.of("simulationDistance", "entityDistance", "biomeBlend", "mipmaps", "framerate", "leafDistance",
				"shadowDistance")) {
			rises(key, numbers);
		}
		rises("renderDistance", IntStream.rangeClosed(2, 128).boxed().toArray());
		rises("horizon", IntStream.rangeClosed(0, 5).boxed().toArray());
		rises("horizonDetail", IntStream.rangeClosed(1, 8).boxed().toArray());
		rises("horizonPlants", IntStream.rangeClosed(0, 72).boxed().toArray());
		rises("horizonPace", 0, 1, 2);
		for (var key : List.of("horizonHaze", "horizonHazeStart", "horizonColor", "horizonBrightness", "horizonReflections",
				"horizonClearness", "horizonWaves",
				"horizonWaveSize", "horizonWaveSpeed")) {
			rises(key, IntStream.rangeClosed(0, 300).boxed().toArray());
		}
		rises("horizonTextures", false, true);
		rises("horizonShadows", false, true);
		rises("mixesBorder", false, true);
		rises("explores", false, true);
		rises("shadesHorizon", false, true);
		rises("shaderResolution", 50, 55, 60, 65, 70, 75, 80, 85, 90, 95, 100);
		rises("nearbyThings", 25, 50, 75, 100);
		rises("leaves", false, true);
		rises("rainReach", IntStream.rangeClosed(3, 10).boxed().toArray());
		rises("living", Living.NONE, Living.SOME, Living.ALL);
		for (var key : List.of("fallingLeaves", "fireflies", "blockPieces", "livingAmount", "livingReach", "leafRest")) {
			rises(key, IntStream.rangeClosed(0, 300).boxed().toArray());
		}
		rises("clouds", CloudStatus.OFF, CloudStatus.FAST, CloudStatus.FANCY);
		rises("graphics", GraphicsPreset.FAST, GraphicsPreset.FANCY, GraphicsPreset.FABULOUS);
		rises("particles", ParticleStatus.MINIMAL, ParticleStatus.DECREASED, ParticleStatus.ALL);
	}

	@Test
	void whatIsOffCostsNothing() {
		for (var key : List.of("sky", "sun", "paintings", "movingWater", "entityShadows")) {
			assertEquals(new Effect(0, 0), Effect.of(key, false), key);
			assertEquals(Effect.MAX_BARS, Effect.of(key, true).quality(), key);
			assertTrue(Effect.of(key, true).load() >= 1, key);
		}
	}

	@Test
	void theBestValueHasAllBars() {
		assertEquals(Effect.MAX_BARS, Effect.of("graphics", GraphicsPreset.FABULOUS).quality());
		assertEquals(Effect.MAX_BARS, Effect.of("shaderResolution", 100).quality());
		assertEquals(Effect.MAX_BARS, Effect.of("mipmaps", 4).quality());
	}

	@Test
	void whatChangesNeitherHasNone() {
		assertNull(Effect.of("christmasChests", 1));
		assertNull(Effect.of("corner", 1));
		assertNull(Effect.of("entityModels", true));
		assertNull(Effect.of("noShaders", ""));
	}

	private static Object value(String name) {
		for (var status : List.of(CloudStatus.values(), GraphicsPreset.values(), ParticleStatus.values())) {
			for (var one : status) {
				if (one.toString().equals(name) || one instanceof GraphicsPreset && one.name().toLowerCase(Locale.ROOT).equals(name)) {
					return one;
				}
			}
		}
		if (name.matches("NONE|SOME|ALL")) {
			return name.equals("NONE") ? Living.NONE : name.equals("SOME") ? Living.SOME : Living.ALL;
		}
		return name.equals("true") || name.equals("false") ? (Object) Boolean.valueOf(name) : Integer.valueOf(name);
	}

	/** docs/LOAD.md says which have another rule. */
	@Test
	void theLoadIsTheMeasuredOne() throws IOException {
		int compared = 0;
		for (var line : Files.readAllLines(Path.of("../docs/LOAD.md"))) {
			var cells = line.split(" *\\| *");
			// The table of the living world has one more
			if (cells.length >= 6 && cells[cells.length - 1].matches("[1-5]")) {
				if (cells[1].equals("leaves") || cells[1].equals("rainReach")) {
					// Belong to Minecraft here, which has other values for them
					continue;
				}
				var effect = Effect.of(cells[1], value(cells[2]));
				if (effect.load() > 0) {
					assertEquals(Integer.parseInt(cells[cells.length - 1]), effect.load(), cells[1] + " " + cells[2]);
				}
				compared++;
			}
		}
		assertTrue(compared > 40, "only " + compared + " values in docs/LOAD.md");
	}
}
