package de.raindancer118.damascium.engine;

import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/** How long the graphics card takes for a part of the frame, told some frames later so that nobody waits. */
final class GpuStopwatch {
	/** Gets the times, some frames late. */
	interface Listener {
		/** @param second which of two ways the frame went, as told to {@link GpuStopwatch#start} */
		void took(boolean second, long nanos);
	}

	/** So many measurements may be on their way at the same time. */
	private static final int FRAMES = 6;

	private final Listener listener;
	/** Two per measurement, one for each end. */
	private final int[] queries = new int[2 * FRAMES];
	private final boolean[] ways = new boolean[FRAMES];
	/** How many measurements there were, and how many of them the listener knows. */
	private int started;
	private int read;
	private boolean isRunning;

	GpuStopwatch(Listener listener) {
		this.listener = listener;
		GL15C.glGenQueries(queries);
	}

	/** Leaves this frame out if the graphics card is too far behind. */
	void start(boolean second) {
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
			listener.took(ways[at], GL33C.glGetQueryObjecti64(queries[2 * at + 1], GL15C.GL_QUERY_RESULT)
					- GL33C.glGetQueryObjecti64(queries[2 * at], GL15C.GL_QUERY_RESULT));
		}
	}

	void stop() {
		if (isRunning) {
			GL33C.glQueryCounter(queries[2 * (started++ % FRAMES) + 1], GL33C.GL_TIMESTAMP);
			isRunning = false;
		}
	}

	void delete() {
		GL15C.glDeleteQueries(queries);
	}
}
