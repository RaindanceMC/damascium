package de.raindancer118.damascium.start;

import org.lwjgl.system.JNI;
import org.lwjgl.system.Library;
import org.lwjgl.system.Platform;

/**
 * Keeps the game from hanging at its end. When a program ends, NVIDIA's driver for Linux waits for its own thread. Once that has reported a
 * mistake of
 * any mod, Java knows the thread, and it wants to sign off there first. But Java has stopped before, so both wait forever.
 */
public final class ProcessExit {
	private ProcessExit() {}

	/** The last thing before Java stops. */
	public static void prepare() {
		if (Platform.get() == Platform.LINUX
				&& Thread.getAllStackTraces().entrySet().stream()
						.anyMatch(entry -> isFromDriver(entry.getKey().getName(), entry.getKey().isDaemon(), entry.getValue()))) {
			skipDriver();
		}
	}

	/** Java gives such names to threads it did not start, and in between they run nothing of it. */
	static boolean isFromDriver(String name, boolean isDaemon, StackTraceElement[] running) {
		return isDaemon && running.length == 0 && name.startsWith("Thread-");
	}

	/**
	 * What is registered last comes first when the program ends, and _exit leaves nothing for the others. All that Java does at the end is
	 * done by then.
	 */
	static void skipDriver() {
		try {
			var c = Library.loadNative(ProcessExit.class, "", "libc.so.6");
			long register = c.getFunctionAddress("on_exit");
			long end = c.getFunctionAddress("_exit");
			if (register != 0 && end != 0) {
				JNI.invokePPI(end, 0L, register);
			}
		} catch (UnsatisfiedLinkError noGlibc) {
			// NVIDIA's driver needs it, so it is not there either
		}
	}
}
