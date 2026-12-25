package de.raindancer118.damascium.engine;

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
	private final long[] begins = new long[FRAMES];
	private final long[] ends = new long[FRAMES];
	private final boolean[] ways = new boolean[FRAMES];
	/** How many measurements there were, and how many of them the listener knows. */
	private int started;
	private int read;
	private boolean isRunning;

	GpuStopwatch(Listener listener) {
		this.listener = listener;
	}

	/** Leaves this frame out if the graphics card is too far behind. */
	void start(boolean second) {
		tellListener();
		isRunning = started - read < FRAMES;
		if (isRunning) {
			ways[started % FRAMES] = second;
			begins[started % FRAMES] = GpuClock.stamp();
		}
	}

	private void tellListener() {
		while (read < started && GpuClock.isKnown(ends[read % FRAMES])) {
			int at = read++ % FRAMES;
			// The last ones from before a pause may be gone
			if (GpuClock.isKept(begins[at])) {
				listener.took(ways[at], GpuClock.nanos(ends[at]) - GpuClock.nanos(begins[at]));
			}
		}
	}

	void stop() {
		if (isRunning) {
			ends[started++ % FRAMES] = GpuClock.stamp();
			isRunning = false;
		}
	}
}
