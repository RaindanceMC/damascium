package de.raindancer118.damascium.start;

import org.lwjgl.system.JNI;
import org.lwjgl.system.Library;
import org.lwjgl.system.Platform;

/**
 * Keeps the game from hanging at its end. When a program ends, NVIDIA's driver for Linux waits for its own thread. Once that thread has
 * reported an OpenGL error to Java, Java knows it, and the thread wants to sign off there before it stops. But Java has stopped already, so
 * both wait forever.
 */
public final class ProcessExit {
	private ProcessExit() {}

	/** Has to be the last thing before Java stops. */
	public static void prepare() {
		if (Platform.get() == Platform.LINUX
				&& Thread.getAllStackTraces().entrySet().stream()
						.anyMatch(entry -> isFromDriver(entry.getKey().getName(), entry.getKey().isDaemon(), entry.getValue()))) {
			skipDriver();
		}
	}

	/**
	 * Java gives such names to threads that it did not start, and they only run Java code while they report something.
	 *
	 * @param stack what the thread is running
	 */
	static boolean isFromDriver(String name, boolean isDaemon, StackTraceElement[] stack) {
		return isDaemon && stack.length == 0 && name.startsWith("Thread-");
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
