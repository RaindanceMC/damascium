package de.raindancer118.damascium.engine;

import java.util.Arrays;

/**
 * Divides the list of visible quads among the opaque layers, and into draws the shared index buffer is long enough for. See frame.glsl and
 * tally.csh.
 */
final class QuadLists {
	static final int COMMAND_BYTES = 20;
	/** Quads per draw. */
	static final int CHUNK = 1 << 16;
	/** As in frame.glsl, far enough apart for no two to share a cache line. */
	static final int COUNTER_BYTES = 128;
	/** The dispatch, then the totals. */
	private static final int HEAD_BYTES = 7 * COUNTER_BYTES;
	/** Sides facing the camera fall into at most this many separate runs per layer. */
	private static final int RUNS = 4;
	/** For so many nanoseconds no picture may need more than half of the list before it gets shorter. */
	static final long PATIENCE = 5_000_000_000L;
	private static final int ALL = Integer.MAX_VALUE;

	/** Where each layer starts in the list, and from the last one on its end. */
	final int[] starts = new int[4];
	/** Draws a layer needs for quads that were drawn before, and again for new ones. */
	int chunks;
	/** The most blocks of quads that all sections together can hand on. */
	int blocks;
	private final int chunk;
	private final int[] quads = new int[Layer.OPAQUE];
	/** The list needs no more room than this. */
	private final int[] room = new int[Layer.OPAQUE];
	/** When a picture needed more than half of it for the last time, in nanoseconds. */
	private long filled;
	private int sections;
	private boolean stale = true;

	QuadLists() {
		this(CHUNK);
	}

	/** @param chunk quads per draw, which tally.csh has to know as well */
	QuadLists(int chunk) {
		this.chunk = chunk;
		Arrays.fill(room, ALL);
	}

	/** Where the draws of a layer start: first those for quads that were drawn before, then as many for new ones. */
	static long offset(int layer, int chunks) {
		return HEAD_BYTES + 2L * layer * chunks * COMMAND_BYTES;
	}

	/**
	 * @param layers the quads of a section per layer.
	 * @param sign 1 if they came, -1 if they went
	 */
	void account(int[] layers, int sign) {
		int all = 0;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			quads[layer] += sign * layers[layer];
			all += layers[layer];
		}
		if (all > 0) {
			sections += sign;
			stale = true;
		}
	}

	/**
	 * @param most quads per layer that the next picture could show. If nobody says that, there is room for all
	 * @param now in nanoseconds
	 */
	void expect(int[] most, long now) {
		boolean isShort = false;
		boolean isLong = false;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			isShort |= most[layer] > room[layer];
			isLong |= withSpare(most[layer]) < Math.min(room[layer], quads[layer]) / 2;
		}
		filled = isLong ? filled : now;
		if (isShort || now - filled >= PATIENCE || room[0] == ALL) {
			Arrays.setAll(room, layer -> withSpare(most[layer]));
			filled = now;
			stale = true;
		}
	}

	private static int withSpare(int quads) {
		return Quads.whole(quads + quads / 4);
	}

	int length() {
		return starts[Layer.OPAQUE];
	}

	/** @return what every frame starts with from now on, or null if that is still the same */
	int[] renew() {
		if (!stale) {
			return null;
		}
		stale = false;
		int length = 0;
		int most = 0;
		int all = 0;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			int count = Math.min(quads[layer], room[layer]);
			starts[layer] = length;
			length += count;
			most = Math.max(most, count);
			all += quads[layer];
		}
		Arrays.fill(starts, Layer.OPAQUE, starts.length, length);
		// Every run of sides can start and end inside of a block
		blocks = all / Quads.BLOCK + 2 * RUNS * Layer.OPAQUE * sections;
		chunks = most / chunk + 1;
		int[] frame = new int[(int) offset(Layer.OPAQUE, chunks) / 4];
		frame[1] = 1;
		frame[2] = 1;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			for (int i = 0; i < chunks; i++) {
				int known = (int) (offset(layer, chunks) / 4) + i * COMMAND_BYTES / 4;
				frame[known + 1] = 1;
				frame[known + 3] = 4 * (starts[layer] + i * chunk);
				int fresh = known + chunks * COMMAND_BYTES / 4;
				frame[fresh + 1] = 1;
				frame[fresh + 3] = 4 * (starts[layer + 1] - (chunks - i) * chunk);
			}
		}
		return frame;
	}
}
