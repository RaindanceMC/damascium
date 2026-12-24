package de.raindancer118.damascium.ui;

import java.util.ArrayDeque;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/**
 * How long a frame really takes: whichever of processor and graphics card needs longer, without waiting for the monitor
 * or a frame limit. Only runs while somebody looks at it.
 */
public final class Meter {
	private static final int FRAMES = 90;
	private static final ArrayDeque<int[]> WAITING = new ArrayDeque<>();
	private static final double[] LAST = new double[FRAMES];
	private static int measured;
	private static boolean wanted;
	private static int[] current;
	private static long started;

	private Meter() {}

	static void watch(boolean watch) {
		wanted = watch;
		measured = 0;
	}

	static void restart() {
		measured = 0;
	}

	/** @return milliseconds, or 0 while there are too few frames to tell */
	static double millis() {
		if (measured < FRAMES) {
			return 0;
		}
		var sorted = LAST.clone();
		java.util.Arrays.sort(sorted);
		return sorted[FRAMES / 2];
	}

	public static void frameStarts() {
		if (!wanted) {
			return;
		}
		started = System.nanoTime();
		current = new int[] {GL15C.glGenQueries(), GL15C.glGenQueries(), 0};
		GL33C.glQueryCounter(current[0], GL33C.GL_TIMESTAMP);
	}

	/** Called before the swap, which waits for everything that should not count. */
	public static void frameEnds() {
		if (current == null) {
			return;
		}
		GL33C.glQueryCounter(current[1], GL33C.GL_TIMESTAMP);
		current[2] = (int) (System.nanoTime() - started);
		WAITING.add(current);
		current = null;
		while (!WAITING.isEmpty() && GL15C.glGetQueryObjecti(WAITING.peek()[1], GL15C.GL_QUERY_RESULT_AVAILABLE) != 0) {
			var frame = WAITING.poll();
			long gpu = GL33C.glGetQueryObjecti64(frame[1], GL15C.GL_QUERY_RESULT)
					- GL33C.glGetQueryObjecti64(frame[0], GL15C.GL_QUERY_RESULT);
			GL15C.glDeleteQueries(frame[0]);
			GL15C.glDeleteQueries(frame[1]);
			LAST[measured++ % FRAMES] = Math.max(gpu, frame[2]) / 1e6;
		}
	}
}
