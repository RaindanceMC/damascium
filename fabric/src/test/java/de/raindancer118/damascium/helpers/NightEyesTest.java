package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.Settings;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NightEyesTest {
	@TempDir
	Path folder;

	@Test
	void offLeavesEveryColorAsItIs() {
		for (int color : new int[] {0xFF000000, 0xFF0A0B1C, 0xFFFFFFFF, 0x12345678}) {
			assertEquals(color, NightEyes.brighter(color, NightEyes.share(0, false)));
			assertEquals(color, NightEyes.brighter(color, NightEyes.share(0, true)));
		}
	}

	/** Whatever was brighter before still is, so torches keep their use. */
	@Test
	void lightStaysBrighterThanDarkness() {
		float share = NightEyes.share(1, false);
		int last = -1;
		for (int gray = 0; gray < 256; gray += 15) {
			int now = NightEyes.brighter(0xFF000000 | gray, share) & 255;
			assertTrue(now > last && now >= gray, gray + " becomes " + now);
			last = now;
		}
		assertEquals(255, last);
	}

	@Test
	void eachPartOfTheColorIsOnItsOwn() {
		assertEquals(0xFF80FF9A, NightEyes.brighter(0xFF00FF33, 0.503F));
	}

	/** prepare.fsh of our pack asks for 0.76 to 0.96, whatever the slider says there has to be a difference. */
	@Test
	void shaderPacksNoticeAllOfTheSlider() {
		int darkest = 0xFF0A0A0A;
		assertTrue((NightEyes.brighter(darkest, NightEyes.share(0.1F, true)) & 255) > 0.76F * 255);
		assertTrue((NightEyes.brighter(darkest, NightEyes.share(0.9F, true)) & 255) < 0.96F * 255);
		assertTrue((NightEyes.brighter(darkest, NightEyes.share(1, true)) & 255) >= 0.96F * 255);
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
