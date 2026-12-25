package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.effects.Living;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PresetTest {
	@TempDir
	Path folder;

	/** Stands for the options of Minecraft. */
	private static final class Fake implements Preset.GameOptions {
		final Map<String, String> values = new TreeMap<>(Map.of("mc.graphics", "FABULOUS", "mc.clouds", "FAST", "mc.particles", "ALL",
				"mc.entityShadows", "true", "mc.biomeBlend", "7", "mc.entityDistance", "5.0", "mc.renderDistance", "21"));

		@Override
		public Map<String, String> now() {
			return new TreeMap<>(values);
		}

		@Override
		public void put(String name, String value) {
			assertTrue(values.containsKey(name), name);
			values.put(name, value);
		}
	}

	private final Fake game = new Fake();

	private Settings settings() {
		return new Settings(folder.resolve("settings"));
	}

	private static Map<String, Object> all(Settings settings) {
		var all = new TreeMap<String, Object>();
		Preset.MINECRAFT.ours().keySet().forEach(name -> all.put(name, settings.value(name)));
		return all;
	}

	@Test
	void aNewInstallationLooksLikeMinecraft() {
		assertEquals(Preset.MINECRAFT, Preset.of(settings(), game));
	}

	@ParameterizedTest
	@EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "OWN")
	void everyPresetIsRecognized(Preset preset) {
		var settings = settings();
		preset.apply(settings, game);
		assertEquals(preset, Preset.of(settings, game));
		preset.ours().forEach((name, value) -> assertEquals(value, settings.value(name), name));
		settings.save();
		assertEquals(preset, Preset.of(settings(), game));
	}

	/** Otherwise something of the one before would be left over. */
	@Test
	void allSetTheSamePartsOfThePicture() {
		var names = Preset.TOASTER.ours().keySet();
		for (var preset : List.of(Preset.INTEGRATED, Preset.DEDICATED)) {
			assertEquals(names, preset.ours().keySet());
			assertEquals(Preset.TOASTER.game().keySet(), preset.game().keySet());
		}
		assertEquals(Preset.MINECRAFT.ours().keySet(), Preset.POTATO.ours().keySet());
		assertTrue(Preset.POTATO.ours().keySet().containsAll(names));
		assertTrue(Preset.MINECRAFT.game().isEmpty());
	}

	@Test
	void anOwnMixComesBackAfterTryingAllOfThem() {
		var settings = settings();
		Living.SOME.apply(settings);
		Atmosphere.SOFT.apply(settings);
		settings.leafDistance = 9;
		settings.rain = false;
		var before = all(settings);
		var gameBefore = game.now();
		assertEquals(Preset.OWN, Preset.of(settings, game));
		for (var preset : List.of(Preset.POTATO, Preset.DEDICATED, Preset.TOASTER, Preset.MINECRAFT, Preset.INTEGRATED, Preset.OWN)) {
			preset.apply(settings, game);
		}
		assertEquals(before, all(settings));
		assertEquals(gameBefore, game.values);
		assertEquals("", settings.ownMix);
	}

	@Test
	void minecraftGetsItsOwnOptionsBack() {
		var settings = settings();
		var before = game.now();
		Preset.POTATO.apply(settings, game);
		assertEquals("OFF", game.values.get("mc.clouds"));
		Preset.MINECRAFT.apply(settings, game);
		assertEquals(before, game.values);
	}

	/** What a preset says nothing about belongs to the player. */
	@Test
	void whatIsChangedBesidesAPresetStays() {
		var settings = settings();
		Preset.INTEGRATED.apply(settings, game);
		settings.christmasChests = 2;
		assertEquals(Preset.INTEGRATED, Preset.of(settings, game));
		Preset.POTATO.apply(settings, game);
		assertEquals(0, settings.christmasChests);
		Preset.TOASTER.apply(settings, game);
		assertEquals(2, settings.christmasChests);
	}

	@Test
	void aChangedPresetIsAnOwnMix() {
		var settings = settings();
		Preset.TOASTER.apply(settings, game);
		game.values.put("mc.renderDistance", "12");
		assertEquals(Preset.OWN, Preset.of(settings, game));
		Preset.DEDICATED.apply(settings, game);
		Preset.OWN.apply(settings, game);
		assertEquals("12", game.values.get("mc.renderDistance"));
		assertEquals(Preset.TOASTER.ours().get("leafDistance"), settings.leafDistance);
	}

	@Test
	void thePotatoGivesUpTheMostAndNothingThatIsNeededToPlay() {
		var settings = settings();
		Atmosphere.FULL.apply(settings);
		Living.ALL.apply(settings);
		Preset.POTATO.apply(settings, game);
		assertEquals(Atmosphere.NONE, Atmosphere.of(settings));
		assertEquals(Living.NONE, Living.of(settings));
		assertFalse(settings.rain || settings.anyParticles || settings.animations);
		assertTrue(settings.itemFrames && settings.paintings && settings.fog && settings.playerNames);
	}

	/** Whoever starts as a potato and then wants the own mix back needs the mixins of the living world. */
	@Test
	void theLivingWorldIsReadyToComeBack() {
		var settings = settings();
		Preset.POTATO.apply(settings, game);
		assertFalse(Extras.needEffects(settings));
		Preset.OWN.apply(settings, game);
		Living.SOME.apply(settings);
		Preset.POTATO.apply(settings, game);
		assertTrue(Extras.needEffects(settings));
	}

	@Test
	void aFileFullOfNonsenseDoesNoHarm() {
		var settings = settings();
		Preset.TOASTER.apply(settings, game);
		settings.ownMix = "nothing=5,mc.unknown=1,leafDistance=many,=,rain";
		Preset.OWN.apply(settings, game);
		assertEquals(Preset.TOASTER.ours().get("leafDistance"), settings.leafDistance);
	}
}
