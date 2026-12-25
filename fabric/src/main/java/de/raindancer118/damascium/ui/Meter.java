package de.raindancer118.damascium.ui;

import de.raindancer118.damascium.engine.GpuClock;
import java.util.ArrayDeque;
import java.util.Arrays;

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
		private final long startStamp = GpuClock.stamp();
		private long endStamp;
		private long cpuNanos;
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
		}
	}

	/** Called before the swap, which waits for everything that should not count. */
	public static void frameEnds() {
		if (current == null) {
			return;
		}
		current.endStamp = GpuClock.stamp();
		current.cpuNanos = System.nanoTime() - current.start;
		WAITING.add(current);
		current = null;
		while (!WAITING.isEmpty() && GpuClock.isKnown(WAITING.peek().endStamp)) {
			var frame = WAITING.poll();
			if (!GpuClock.isKept(frame.startStamp)) {
				continue;
			}
			long gpuNanos = GpuClock.nanos(frame.endStamp) - GpuClock.nanos(frame.startStamp);
			FRAME_MILLIS[measured++ % SAMPLES] = Math.max(gpuNanos, frame.cpuNanos) / 1e6;
			if (frame.belongsTo != null) {
				frame.belongsTo.frames++;
				frame.belongsTo.cpuNanos += frame.cpuNanos;
				frame.belongsTo.gpuNanos += gpuNanos;
			}
		}
	}
}
