package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.system.JNI;
import org.lwjgl.system.Library;

class ProcessExitTest {
	/** Ends with 7, unless something that waits forever, like the driver, comes in between. */
	public static final class Ending {
		public static void main(String[] arguments) {
			var c = Library.loadNative(ProcessExitTest.class, "", "libc.so.6");
			JNI.invokePPI(c.getFunctionAddress("pause"), 0L, c.getFunctionAddress("on_exit"));
			if (arguments[0].equals("protected")) {
				ProcessExit.skipDriver();
			}
			System.exit(7);
		}
	}

	/** With a folder of its own for each process: one would overwrite the libraries that the other one has just loaded. */
	@TempDir
	private Path unpacked;

	private Process end(String how) throws IOException {
		return new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), "-Xmx64m",
				"-Dorg.lwjgl.system.SharedLibraryExtractPath=" + unpacked.resolve(how), "-cp", System.getProperty("java.class.path"),
				Ending.class.getName(), how)
				.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
	}

	@Test
	@EnabledOnOs(OS.LINUX)
	void endsWithTheSameCodeWhateverTheDriverWaitsFor() throws Exception {
		var hanging = end("alone");
		var ending = end("protected");
		try {
			assertTrue(ending.waitFor(20, TimeUnit.SECONDS));
			assertEquals(7, ending.exitValue());
			assertFalse(hanging.waitFor(1, TimeUnit.SECONDS), "without the protection it has to hang, else this shows nothing");
		} finally {
			hanging.destroyForcibly();
			ending.destroyForcibly();
		}
	}

	@Test
	void findsTheDriver() throws IOException {
		var maps = unpacked.resolve("maps");
		Files.writeString(maps, "7f00-7f01 r-xp 0 00:1c 5 /usr/lib/libc.so.6\n7f02-7f03 rw-p 0 00:00 0 [heap]\n");
		assertFalse(ProcessExit.hasDriver(maps));
		for (var library : List.of("libnvidia-glcore.so.620.85.02", "libnvidia-eglcore.so.595.112.13")) {
			Files.writeString(maps, "7f00-7f01 r-xp 0 00:1c 5 /usr/lib/libc.so.6\n7f04-7f05 r-xp 0 00:1c 6 /usr/lib/" + library + "\n");
			assertTrue(ProcessExit.hasDriver(maps), library);
		}
		assertFalse(ProcessExit.hasDriver(unpacked.resolve("nothing")));
	}
}
