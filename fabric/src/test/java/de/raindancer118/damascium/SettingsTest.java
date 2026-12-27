package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.effects.Living;
import de.raindancer118.damascium.helpers.Crosshair;
import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsTest {
	@TempDir
	Path folder;

	@Test
	void remembersChanges() {
		var file = folder.resolve("config/damascium.properties");
		var settings = new Settings(file);
		settings.titleScreen = true;
		settings.save();
		assertTrue(new Settings(file).titleScreen);
		assertTrue(new Settings(file).renderer);
	}

	@Test
	void tellsWhatThePlayerHasChanged() throws IOException {
		var file = folder.resolve("damascium.properties");
		assertEquals("", new Settings(file).changes());
		Files.writeString(file, "horizon=128\nrenderer=true\nzoom=false\nhiddenParticles=minecraft:flame\n");
		assertEquals("hiddenParticles=minecraft:flame, zoom=false, horizon=128", new Settings(file).changes());
	}

	@Test
	void onlyTheLoadingScreenIsOnByDefault() {
		var settings = new Settings(folder.resolve("none.properties"));
		assertTrue(settings.loadingScreen);
		assertFalse(settings.titleScreen);
		assertFalse(settings.worldScreens);
	}

	@Test
	void keepsNumbersWithinReason() throws IOException {
		var file = folder.resolve("damascium.properties");
		Files.writeString(file, "shaderResolution=0\nleafDistance=1000\nnearbyThings=-5\nhorizon=9999\nhorizonError=0\n"
				+ "horizonPlants=100\nhorizonHaze=-1\nhorizonWarmth=-200\nhorizonPace=7\n");
		var settings = new Settings(file);
		assertEquals(50, settings.shaderResolution);
		assertEquals(Preset.EVERYWHERE, settings.leafDistance);
		assertEquals(25, settings.nearbyThings);
		assertEquals(Settings.FARTHEST_HORIZON, settings.horizon);
		assertEquals(1, settings.horizonError);
		assertEquals(Settings.ALL_PLANTS, settings.horizonPlants);
		assertEquals(0, settings.horizonHaze);
		assertEquals(-100, settings.horizonWarmth);
		assertEquals(2, settings.horizonPace);
	}

	@Test
	void remembersTheParticlesThatAreLeftOut() {
		var file = folder.resolve("damascium.properties");
		var settings = new Settings(file);
		settings.hiddenParticles = "minecraft:flame,minecraft:smoke";
		settings.save();
		assertEquals("minecraft:flame,minecraft:smoke", new Settings(file).hiddenParticles);
	}

	@Test
	void nothingIsLeftOutAtFirst() throws IllegalAccessException {
		var settings = new Settings(folder.resolve("none.properties"));
		var optional = Set.of("titleScreen", "worldScreens", "coordinates", "calmDebug", "instantSneak", "adaptiveSync",
				"previewInWorld", "explores", "skinDepth", "bendingCapes", "lookedAt", "gearState", "effectTimes", "pickedUp",
				"tooltipPictures", "smoothLids", "chatSlide", "bushyLeaves", "fullPetals", "fluffyWool", "redstoneSigns");
		var living = Arrays.stream(Living.class.getRecordComponents()).map(RecordComponent::getName).toList();
		for (var field : Settings.class.getFields()) {
			String name = field.getName();
			if (field.getType() == boolean.class) {
				assertEquals(!optional.contains(name) && !living.contains(name), field.getBoolean(settings), name);
			}
		}
	}

	/** Whoever wants another look than that of Minecraft asks for it. */
	@Test
	void nothingLivesAtFirst() {
		assertEquals(Living.NONE, Living.of(new Settings(folder.resolve("none.properties"))));
	}

	/** What can be chosen from a list is counted here and there. */
	@Test
	void theLastOfEachListCanBeChosen() throws IOException {
		var file = folder.resolve("damascium.properties");
		Files.writeString(file, "crosshair=99\ncrosshairColor=99\nchatHistory=99999\ncameraLean=-3\nlowHealth=101\n");
		var settings = new Settings(file);
		assertEquals(Crosshair.Shape.values().length - 1, settings.crosshair);
		assertEquals(Crosshair.COLORS.length - 1, settings.crosshairColor);
		assertEquals(4000, settings.chatHistory);
		assertEquals(0, settings.cameraLean);
		assertEquals(100, settings.lowHealth);
	}

	@Test
	void survivesABrokenFile() throws IOException {
		var file = folder.resolve("damascium.properties");
		Files.writeString(file, "renderer=false\nunknown=1\nloadingScreen=\\u00zz\n");
		assertTrue(new Settings(file).loadingScreen);
	}

	/** The disk may be full, or the folder not ours. That is no reason to end the game. */
	@Test
	void theGameGoesOnIfTheyCannotBeSaved() throws IOException {
		var inTheWay = Files.createFile(folder.resolve("config"));
		var settings = new Settings(inTheWay.resolve("damascium.properties"));
		settings.save();
		assertTrue(Files.isRegularFile(inTheWay));
	}
}
