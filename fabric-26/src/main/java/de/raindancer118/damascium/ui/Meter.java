package de.raindancer118.damascium.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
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
	/** The graphics card is never that many frames behind. If it is, some frames are not measured. */
	private static final int SLOTS = 16;
	/** Of the frames that had the slots before. */
	private static final long[] LAST_STARTS = new long[SLOTS];
	private static final ArrayDeque<Frame> WAITING = new ArrayDeque<>();

	private static boolean isEnabled;
	/** Two timestamps for each slot. Null until somebody measures. */
	private static GpuQueryPool times;
	private static int nextSlot;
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
		private final int slot = nextSlot;
		private long cpuNanos;

		/** @return -1 as long as it is not known. Until the graphics card gets there, the slot has the times of an older frame */
		private long gpuNanos() {
			var both = times.getValues(slot * 2, 2);
			long from = both[0].orElse(0);
			long to = both[1].orElse(0);
			if (from == 0 || from == LAST_STARTS[slot] || to < from) {
				return -1;
			}
			LAST_STARTS[slot] = from;
			return (long) ((to - from) * (double) RenderSystem.getDevice().getDeviceInfo().timestampPeriod());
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
		if (isEnabled && WAITING.size() < SLOTS - 1) {
			if (times == null) {
				times = RenderSystem.getDevice().createTimestampQueryPool(2 * SLOTS);
			}
			current = new Frame();
			RenderSystem.getDevice().createCommandEncoder().writeTimestamp(times, current.slot * 2);
		}
	}

	/** Called before the commands go to the graphics card. What comes after that waits for things that should not count. */
	public static void frameEnds() {
		if (current == null) {
			return;
		}
		RenderSystem.getDevice().createCommandEncoder().writeTimestamp(times, current.slot * 2 + 1);
		current.cpuNanos = System.nanoTime() - current.start;
		WAITING.add(current);
		nextSlot = (nextSlot + 1) % SLOTS;
		current = null;
		long gpuNanos;
		while (!WAITING.isEmpty() && (gpuNanos = WAITING.peek().gpuNanos()) >= 0) {
			var frame = WAITING.poll();
			FRAME_MILLIS[measured++ % SAMPLES] = Math.max(gpuNanos, frame.cpuNanos) / 1e6;
			if (frame.belongsTo != null) {
				frame.belongsTo.frames++;
				frame.belongsTo.cpuNanos += frame.cpuNanos;
				frame.belongsTo.gpuNanos += gpuNanos;
			}
		}
	}
}
