package de.raindancer118.damascium.ui;

import java.util.ArrayDeque;
import java.util.Arrays;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/**
 * How long a frame really takes: whichever of processor and graphics card needs longer, without waiting for the monitor or a frame limit.
 *
 * <p>The graphics card notes the time at both ends of a frame. It answers some frames later, so the frames wait in a queue until then and
 * nobody waits for the card. Only runs while the settings are open.
 */
public final class Meter {
	/** The median of so many frames, a single hitch does not change it. */
	private static final int SAMPLES = 90;
	private static final double[] FRAME_MILLIS = new double[SAMPLES];
	private static final ArrayDeque<Frame> WAITING = new ArrayDeque<>();

	private static boolean isEnabled;
	private static int measured;
	/** Null between two frames. */
	private static Frame current;
	/** Null if nobody wants one. */
	private static Tally tally;

	/** Whoever wants to know more than the median gets all frames of a while together. */
	static final class Tally {
		int frames;
		long cpuNanos;
		long gpuNanos;
	}

	/** Two timestamps of the graphics card, and what the processor took. */
	private static final class Frame {
		private final Tally belongsTo = tally;
		private final long start = System.nanoTime();
		private final int startQuery = GL15C.glGenQueries();
		private final int endQuery = GL15C.glGenQueries();
		private long cpuNanos;

		private boolean isAnswered() {
			return GL15C.glGetQueryObjecti(endQuery, GL15C.GL_QUERY_RESULT_AVAILABLE) != 0;
		}

		private long gpuNanos() {
			return GL33C.glGetQueryObjecti64(endQuery, GL15C.GL_QUERY_RESULT)
					- GL33C.glGetQueryObjecti64(startQuery, GL15C.GL_QUERY_RESULT);
		}

		private void free() {
			GL15C.glDeleteQueries(startQuery);
			GL15C.glDeleteQueries(endQuery);
		}
	}

	private Meter() {}

	static void setEnabled(boolean enabled) {
		isEnabled = enabled;
		restart();
	}

	/** Forgets what was measured, after a change. */
	static void restart() {
		measured = 0;
	}

	/** @param to gets all frames that begin from now on, a bit after they are finished. Null for nobody */
	static void tally(Tally to) {
		tally = to;
	}

	/** @return 0 while there are too few frames to tell */
	static double medianMillis() {
		if (measured < SAMPLES) {
			return 0;
		}
		var sorted = FRAME_MILLIS.clone();
		Arrays.sort(sorted);
		return sorted[SAMPLES / 2];
	}

	public static void frameStarts() {
		if (isEnabled) {
			current = new Frame();
			GL33C.glQueryCounter(current.startQuery, GL33C.GL_TIMESTAMP);
		}
	}

	/** Called before the swap, which waits for everything that should not count. */
	public static void frameEnds() {
		if (current == null) {
			return;
		}
		GL33C.glQueryCounter(current.endQuery, GL33C.GL_TIMESTAMP);
		current.cpuNanos = System.nanoTime() - current.start;
		WAITING.add(current);
		current = null;
		while (!WAITING.isEmpty() && WAITING.peek().isAnswered()) {
			var frame = WAITING.poll();
			long gpuNanos = frame.gpuNanos();
			FRAME_MILLIS[measured++ % SAMPLES] = Math.max(gpuNanos, frame.cpuNanos) / 1e6;
			if (frame.belongsTo != null) {
				frame.belongsTo.frames++;
				frame.belongsTo.cpuNanos += frame.cpuNanos;
				frame.belongsTo.gpuNanos += gpuNanos;
			}
			frame.free();
		}
	}
}
