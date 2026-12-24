package de.raindancer118.damascium.engine;

/**
 * How long the render thread may work on the terrain within one frame, so that no frame stalls while many sections change at once. A long
 * frame may spend more, otherwise the workers would wait for the next one most of the time.
 */
final class TimeBudget {
	/** For taking over finished meshes. */
	private static final long UPLOAD_NANOS = 2_000_000;
	/** For copying blocks for the workers. */
	private static final long COPY_NANOS = 1_000_000;
	/** Both of the above may take this part of a long frame instead, up to a limit. */
	private static final int URGENT_SHARE = 6;
	private static final long MOST_URGENT_NANOS = 5_000_000;
	/** What nobody looks at gets this part of the time between two frames. */
	private static final int SPARE_SHARE = 16;
	private static final long LEAST_SPARE_NANOS = 40_000;
	/** More of it as long as there are holes behind a camera that stays around. Whoever turns around would see them. */
	private static final int CATCH_UP_SHARE = 4;
	private static final long LEAST_CATCH_UP_NANOS = 250_000;

	private long lastFrame;
	private long urgentNanos;
	private long spareNanos;

	TimeBudget(long now) {
		lastFrame = now;
	}

	/** @param catchUp whether sections that nobody looks at are missing, and there is time to build them */
	void beginFrame(long now, boolean catchUp) {
		long frame = now - lastFrame;
		lastFrame = now;
		urgentNanos = Math.min(frame / URGENT_SHARE, MOST_URGENT_NANOS);
		spareNanos = catchUp ? Math.clamp(frame / CATCH_UP_SHARE, LEAST_CATCH_UP_NANOS, COPY_NANOS)
				: Math.clamp(frame / SPARE_SHARE, LEAST_SPARE_NANOS, COPY_NANOS);
	}

	/** @return when to stop uploading that starts now, as {@link System#nanoTime} */
	long uploadEnd() {
		return System.nanoTime() + Math.max(UPLOAD_NANOS, urgentNanos);
	}

	long copyEnd() {
		return System.nanoTime() + Math.max(COPY_NANOS, urgentNanos);
	}

	/** @return the same for work on sections that nobody looks at */
	long spareEnd() {
		return System.nanoTime() + spareNanos;
	}
}
