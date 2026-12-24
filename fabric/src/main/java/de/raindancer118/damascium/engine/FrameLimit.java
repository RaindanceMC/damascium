package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import java.util.ArrayDeque;
import org.lwjgl.opengl.GL32C;

/**
 * Lets the processor get only as many pictures ahead of the graphics card as the player chose. {@link FramePacing} finds it out by itself.
 */
final class FrameLimit {
	private static final long LONGEST = 1_000_000_000;
	private static final ArrayDeque<Long> FENCES = new ArrayDeque<>();

	private FrameLimit() {}

	/** After a picture went to the window. */
	static void next() {
		int most = Settings.get().framesAhead;
		if (most == 0 && FENCES.isEmpty()) {
			return;
		}
		if (most > 0) {
			FENCES.add(GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0));
		}
		while (FENCES.size() > most) {
			long fence = FENCES.poll();
			if (most > 0) {
				GL32C.glClientWaitSync(fence, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, LONGEST);
			}
			GL32C.glDeleteSync(fence);
		}
	}
}
