package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AtmosphereTest {
	@TempDir
	Path folder;

	@Test
	void aNewInstallationLooksLikeMinecraft() {
		assertEquals(Atmosphere.NONE, Atmosphere.of(new Settings(folder.resolve("settings"))));
	}

	@Test
	void whatIsAppliedIsWhatIsThere() {
		var settings = new Settings(folder.resolve("settings"));
		for (var look : new Atmosphere[] {Atmosphere.SOFT, Atmosphere.FULL, Atmosphere.NONE}) {
			look.apply(settings);
			settings.keepWithinReason();
			assertEquals(look, Atmosphere.of(settings));
		}
	}

	/** Otherwise the key for all extras would leave some of it on. */
	@Test
	void allOfItIsAnExtra() {
		for (var name : Atmosphere.names()) {
			assertEquals(0, Extras.PLAIN.get(name), name);
		}
	}
}
