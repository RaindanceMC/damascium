package de.raindancer118.damascium.start;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.lwjgl.system.JNI;
import org.lwjgl.system.Library;
import org.lwjgl.system.Platform;

/**
 * Keeps the game from hanging or crashing at its end. When a program ends, NVIDIA's driver for Linux cleans up while its own threads are
 * still running. One that has reported an OpenGL error to Java wants to sign off there before it stops, but Java has stopped already, so
 * both wait forever. With EGL, one may still use what is gone by then, and the game that was closed is taken for a crashed one.
 */
public final class ProcessExit {
	/** What the libraries of the driver are called, no matter whether they are for GLX or for EGL. */
	private static final String DRIVER = "/libnvidia-";

	private ProcessExit() {}

	/** Has to be the last thing before Java stops. */
	public static void prepare() {
		if (Platform.get() == Platform.LINUX && hasDriver(Path.of("/proc/self/maps"))) {
			skipDriver();
		}
	}

	/** @param maps lists what is in the memory of a program */
	static boolean hasDriver(Path maps) {
		try (var lines = Files.lines(maps, StandardCharsets.ISO_8859_1)) {
			return lines.anyMatch(line -> line.contains(DRIVER));
		} catch (IOException | UncheckedIOException ignored) {
			return false;
		}
	}

	/**
	 * Registers {@code _exit} for the end of the program. What is registered last runs first, and {@code _exit} leaves nothing for the
	 * others, among them the driver. All that Java does at the end is done by then.
	 */
	static void skipDriver() {
		try {
			var libc = Library.loadNative(ProcessExit.class, "", "libc.so.6");
			long onExit = libc.getFunctionAddress("on_exit");
			long exit = libc.getFunctionAddress("_exit");
			if (onExit != 0 && exit != 0) {
				JNI.invokePPI(exit, 0L, onExit);
			}
		} catch (UnsatisfiedLinkError ignored) {
			// Without glibc there is no driver of NVIDIA either
		}
	}
}
