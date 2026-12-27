package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.commands.GpuQueryPool;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;

/** How long the graphics card takes for a part of the frame, told some frames later so that nobody waits. */
final class GpuStopwatch implements AutoCloseable {
	/** Gets the times, some frames late. */
	interface Listener {
		/** @param second which of two ways the frame went, as told to {@link GpuStopwatch#start} */
		void took(boolean second, long nanos);
	}

	/** So many measurements may be on their way at the same time. */
	private static final int FRAMES = 6;

	private final Listener listener;
	/** Two per measurement, one for each end. */
	private final GpuQueryPool times;
	/** How many nanoseconds one step of its clock takes. */
	private final double period;
	private final boolean[] ways = new boolean[FRAMES];
	/** How many measurements there were, and how many of them the listener knows. */
	private int started;
	private int read;
	private boolean isRunning;

	/** @return null if the graphics card has no clock */
	static GpuStopwatch create(GpuDevice device, Listener listener) {
		return device.getDeviceInfo().timestampPeriod() > 0 ? new GpuStopwatch(device, listener) : null;
	}

	private GpuStopwatch(GpuDevice device, Listener listener) {
		this.listener = listener;
		times = device.createTimestampQueryPool(2 * FRAMES);
		period = device.getDeviceInfo().timestampPeriod();
	}

	/** Leaves this frame out if the graphics card is too far behind. */
	void start(RenderPass pass, boolean second) {
		tellListener();
		isRunning = started - read < FRAMES;
		if (isRunning) {
			ways[started % FRAMES] = second;
			pass.writeTimestamp(times, 2 * (started % FRAMES));
		}
	}

	private void tellListener() {
		while (read < started) {
			var pair = times.getValues(2 * (read % FRAMES), 2);
			if (pair[0].isEmpty() || pair[1].isEmpty()) {
				break;
			}
			listener.took(ways[read++ % FRAMES], Math.round((pair[1].getAsLong() - pair[0].getAsLong()) * period));
		}
	}

	/** May be another pass, if it comes later in the same frame. */
	void stop(RenderPass pass) {
		if (isRunning) {
			pass.writeTimestamp(times, 2 * (started++ % FRAMES) + 1);
			isRunning = false;
		}
	}

	@Override
	public void close() {
		times.close();
	}
}
