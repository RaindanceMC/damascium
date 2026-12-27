package de.raindancer118.damascium.engine;

import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/** Like {@link GpuStopwatch}, but past Minecraft and without a pass. */
final class PackStopwatch {
	/** So many measurements may be on their way at the same time. */
	private static final int FRAMES = 6;

	private final GpuStopwatch.Listener listener;
	/** Two per measurement, one for each end. */
	private final int[] queries = new int[2 * FRAMES];
	private final boolean[] ways = new boolean[FRAMES];
	/** How many measurements there were, and how many of them the listener knows. */
	private int started;
	private int read;
	private boolean isRunning;

	PackStopwatch(GpuStopwatch.Listener listener) {
		this.listener = listener;
	}

	/** Leaves this frame out if the graphics card is too far behind. */
	void start(boolean second) {
		if (queries[0] == 0) {
			GL15C.glGenQueries(queries);
		}
		tellListener();
		isRunning = started - read < FRAMES;
		if (isRunning) {
			ways[started % FRAMES] = second;
			GL33C.glQueryCounter(queries[2 * (started % FRAMES)], GL33C.GL_TIMESTAMP);
		}
	}

	private void tellListener() {
		while (read < started && GL15C.glGetQueryObjecti(queries[2 * (read % FRAMES) + 1], GL15C.GL_QUERY_RESULT_AVAILABLE) != 0) {
			int at = read++ % FRAMES;
			listener.took(ways[at], time(2 * at + 1) - time(2 * at));
		}
	}

	private long time(int query) {
		return GL33C.glGetQueryObjecti64(queries[query], GL15C.GL_QUERY_RESULT);
	}

	void stop() {
		if (isRunning) {
			GL33C.glQueryCounter(queries[2 * (started++ % FRAMES) + 1], GL33C.GL_TIMESTAMP);
			isRunning = false;
		}
	}

	void close() {
		GL15C.glDeleteQueries(queries);
	}
}
