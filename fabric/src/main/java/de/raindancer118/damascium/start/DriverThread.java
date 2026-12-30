package de.raindancer118.damascium.start;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL43C;

/**
 * NVIDIA's driver hands commands to a thread of its own. An array object can keep an old place of a buffer that way and draw whatever else
 * lies in the memory of the card. The sky is one buffer that is filled once: with many mods only stripes were left of it, and they moved.
 */
public final class DriverThread {
	private DriverThread() {}

	/** The driver gives up that thread once messages have to come at the moment they are about. None are asked for. */
	public static void stop() {
		var can = GL.getCapabilities();
		if ((can.OpenGL43 || can.GL_KHR_debug) && isNvidia(GL11C.glGetString(GL11C.GL_VENDOR))) {
			GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS);
		}
	}

	static boolean isNvidia(String vendor) {
		return vendor != null && vendor.startsWith("NVIDIA");
	}
}
