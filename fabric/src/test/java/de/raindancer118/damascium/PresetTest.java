package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PresetTest {
	@TempDir
	Path folder;

	private Settings fresh() {
		return new Settings(folder.resolve("none.properties"));
	}

	@Test
	void aNewInstallationLooksLikeMinecraft() {
		assertEquals(Preset.MINECRAFT, Preset.of(fresh()));
	}

	@Test
	void everyPresetSetsAllItKnows() {
		var settings = fresh();
		for (var preset : new Preset[] {Preset.BALANCED, Preset.FASTEST, Preset.MINECRAFT}) {
			preset.apply(settings);
			assertEquals(preset, Preset.of(settings));
		}
	}

	@Test
	void speedDoesNotHideWhatPeopleHaveHungUp() {
		var settings = fresh();
		Preset.FASTEST.apply(settings);
		assertTrue(settings.itemFrames && settings.paintings);
		assertFalse(Preset.FASTEST.rain());
		assertFalse(Preset.FASTEST.anyParticles());
	}

	@Test
	void anOwnMixCanBePutBack() {
		var settings = fresh();
		settings.leafDistance = 3;
		var mix = Preset.of(settings);
		assertNotEquals(Preset.MINECRAFT, mix);
		Preset.FASTEST.apply(settings);
		mix.apply(settings);
		assertEquals(mix, Preset.of(settings));
	}
}
