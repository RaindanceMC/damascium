package de.raindancer118.damascium.engine;

import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/** Every now and then, when the card reaches each mark of a picture. The answer is only asked for once it must be there. */
final class GpuTimestamps {
	/** Asking makes the thread of the driver finish first, so not in every picture. */
	private static final int EVERY = 32;
	private static final int LATER = 4;

	private final int[] queries = new int[FrameStart.MOST_MARKS + 1];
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
			if (queries[0] == 0) {
				GL15C.glGenQueries(queries);
			}
		}
	}

	void mark() {
		if (taking) {
			GL33C.glQueryCounter(queries[marks++], GL33C.GL_TIMESTAMP);
		}
	}

	void end(FrameStart rest) {
		if (taking) {
			GL33C.glQueryCounter(queries[marks], GL33C.GL_TIMESTAMP);
			taking = false;
			taken = true;
		} else if (taken && pictures >= LATER && GL15C.glGetQueryObjecti(queries[marks], GL15C.GL_QUERY_RESULT_AVAILABLE) != 0) {
			taken = false;
			long end = GL33C.glGetQueryObjecti64(queries[marks], GL15C.GL_QUERY_RESULT);
			for (int i = 0; i < marks; i++) {
				left[i] = end - GL33C.glGetQueryObjecti64(queries[i], GL15C.GL_QUERY_RESULT);
			}
			rest.measured(left, marks);
		}
	}
}
