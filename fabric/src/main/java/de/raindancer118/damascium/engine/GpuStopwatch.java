package de.raindancer118.damascium.engine;

import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/** How long the graphics card takes for a part of the frame, told some frames later so that nobody waits. */
final class GpuStopwatch {
	interface Listener {
		void took(boolean second, long nanos);
	}

	private static final int FRAMES = 6;

	private final Listener listener;
	private final int[] queries = new int[2 * FRAMES];
	private final boolean[] ways = new boolean[FRAMES];
	private int started;
	private int read;
	private boolean running;

	GpuStopwatch(Listener listener) {
		this.listener = listener;
		GL15C.glGenQueries(queries);
	}

	void start(boolean second) {
		while (read < started && GL15C.glGetQueryObjecti(queries[2 * (read % FRAMES) + 1], GL15C.GL_QUERY_RESULT_AVAILABLE) != 0) {
			int at = read++ % FRAMES;
			listener.took(ways[at], GL33C.glGetQueryObjecti64(queries[2 * at + 1], GL15C.GL_QUERY_RESULT)
					- GL33C.glGetQueryObjecti64(queries[2 * at], GL15C.GL_QUERY_RESULT));
		}
		running = started - read < FRAMES;
		if (running) {
			ways[started % FRAMES] = second;
			GL33C.glQueryCounter(queries[2 * (started % FRAMES)], GL33C.GL_TIMESTAMP);
		}
	}

	void stop() {
		if (running) {
			GL33C.glQueryCounter(queries[2 * (started++ % FRAMES) + 1], GL33C.GL_TIMESTAMP);
			running = false;
		}
	}

	void delete() {
		GL15C.glDeleteQueries(queries);
	}
}
