package de.raindancer118.damascium.duel;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GLDebugMessageCallback;
import org.lwjgl.opengl.KHRDebug;

/**
 * Says which call the graphics driver complains about: -Dduel.loud=true. The driver does nothing beside the game then, so that is no time
 * to measure.
 */
final class Loud {
	private static final boolean ON = Boolean.getBoolean("duel.loud");
	private static GLDebugMessageCallback callback;

	private Loud() {}

	/** After every frame, because other mods put theirs in its place. */
	static void listen() {
		if (!ON) {
			return;
		}
		if (callback == null) {
			callback = GLDebugMessageCallback.create((source, type, id, severity, length, message, user) -> {
				if (type == GL43C.GL_DEBUG_TYPE_ERROR) {
					System.out.println("LOUD " + GLDebugMessageCallback.getMessage(length, message));
					StackWalker.getInstance()
							.walk(frames -> frames.skip(1).filter(frame -> !frame.getClassName().startsWith("org.lwjgl.system")).limit(14)
									.toList())
							.forEach(frame -> System.out.println("LOUD     " + frame));
				}
			});
		}
		GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT);
		GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS);
		KHRDebug.glDebugMessageCallback(callback, 0);
	}
}
