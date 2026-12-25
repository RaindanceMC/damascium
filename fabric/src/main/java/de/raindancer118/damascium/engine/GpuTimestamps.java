package de.raindancer118.damascium.engine;

/** Every now and then, when the card reaches each mark of a picture. The answer is only asked for once it must be there. */
final class GpuTimestamps {
	/** What is left after each mark hardly changes from one picture to the next. */
	private static final int EVERY = 32;
	private static final int LATER = 4;

	private final long[] stamps = new long[FrameStart.MOST_MARKS + 1];
	private final long[] left = new long[FrameStart.MOST_MARKS];
	private int pictures;
	private int marks;
	private boolean taking;
	private boolean taken;

	/** @param worthIt whether the pictures take long enough for it to matter */
	void begin(boolean worthIt) {
		pictures++;
		taking = worthIt && !taken && pictures >= EVERY;
		if (taking) {
			pictures = 0;
			marks = 0;
		}
	}

	void mark() {
		if (taking) {
			stamps[marks++] = GpuClock.stamp();
		}
	}

	void end(FrameStart rest) {
		if (taking) {
			stamps[marks] = GpuClock.stamp();
			taking = false;
			taken = true;
		} else if (taken && pictures >= LATER && GpuClock.isKnown(stamps[marks])) {
			taken = false;
			if (marks > 0 && !GpuClock.isKept(stamps[0])) {
				return;
			}
			long end = GpuClock.nanos(stamps[marks]);
			for (int i = 0; i < marks; i++) {
				left[i] = end - GpuClock.nanos(stamps[i]);
			}
			rest.measured(left, marks);
		}
	}
}
