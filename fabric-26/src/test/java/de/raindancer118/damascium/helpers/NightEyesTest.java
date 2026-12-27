package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.raindancer118.damascium.Settings;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;

class NightEyesTest {
	@TempDir
	Path folder;

	/** With all of it on, light still makes a difference. */
	@Test
	void darknessNeverBecomesWhite() {
		assertEquals(0, NightEyes.share(0, false));
		assertEquals(0.9F, NightEyes.share(1, false));
	}

	@Test
	void eyesGetUsedToItNoMatterHowLongPicturesTake() {
		float one = NightEyes.closer(0, 1, 0.1);
		float two = NightEyes.closer(NightEyes.closer(0, 1, 0.03), 1, 0.07);
		assertEquals(one, two, 1e-6);
		assertEquals(1, NightEyes.closer(0.5F, 1, 2));
		assertEquals(0.4F, NightEyes.closer(0.4F, 0.4F, 0.01));
	}

	@Test
	void theKeyRemembersHowMuchItWas() {
		var settings = new Settings(folder.resolve("none.properties"));
		assertEquals(0, settings.nightEyes);
		NightEyes.turn(settings);
		assertEquals(60, settings.nightEyes);
		settings.nightEyes = 35;
		NightEyes.turn(settings);
		assertEquals(0, settings.nightEyes);
		NightEyes.turn(settings);
		assertEquals(35, settings.nightEyes);
	}
}
