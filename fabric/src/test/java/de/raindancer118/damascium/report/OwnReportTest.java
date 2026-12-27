package de.raindancer118.damascium.report;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.raindancer118.damascium.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OwnReportTest {
	@TempDir
	Path folder;

	private Settings settings(String text) throws IOException {
		return new Settings(Files.writeString(folder.resolve("damascium.properties"), text));
	}

	@Test
	void tellsTheVersionAndWhatIsDifferent() throws IOException {
		assertEquals("0.1.0, settings as in a new installation", OwnReport.version("0.1.0", settings(""), ""));
		assertEquals("0.1.0, zoom=false, horizon=128", OwnReport.version("0.1.0", settings("horizon=128\nzoom=false"), ""));
		assertEquals("0.1.0, zoom=false, without memory,batch.", OwnReport.version("0.1.0", settings("zoom=false"), "memory,batch."));
	}

	@Test
	void whatCannotBeToldDoesNotHideTheCrash() {
		assertEquals("unknown, java.lang.NoClassDefFoundError: Engine", OwnReport.guarded(() -> {
			throw new NoClassDefFoundError("Engine");
		}));
		assertEquals("drawn", OwnReport.guarded(() -> "drawn"));
	}

	@Test
	void tellsWhyAShaderPackIsNotInUse() {
		assertEquals("none", OwnReport.pack("", null));
		assertEquals("BSL.zip", OwnReport.pack("BSL.zip", null));
		assertEquals("BSL.zip, does not work: final.fsh", OwnReport.pack("BSL.zip", "final.fsh\n0(12) : error C0000"));
	}
}
