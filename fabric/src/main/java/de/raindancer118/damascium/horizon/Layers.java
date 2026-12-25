package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.util.Arrays;

/** The blocks of 16 layers of a chunk. There are few different ones, so whatever has to be known about them is only looked up once. */
final class Layers {
	private static final int SIDE = ChunkScan.SIDE;
	static final int BLOCKS = SIDE * SIDE * SIDE;
	private static final int NONE = -1;

	/** Which of the {@link #states} each block has, along x first, then z, then up. Means nothing if there is only one. */
	final int[] blocks = new int[BLOCKS];
	/** Numbers of block states. Some may not be in use. */
	int[] states = new int[SIDE];
	int count;
	private final Int2IntOpenHashMap places = new Int2IntOpenHashMap();

	Layers() {
		places.defaultReturnValue(NONE);
	}

	/** All blocks are the same. */
	void fill(int state) {
		states[0] = state;
		count = 1;
	}

	/** Somebody fills in {@link #blocks} and so many {@link #states}. */
	void begin(int count) {
		this.count = count;
		if (states.length < count) {
			states = new int[count];
		}
	}

	/** For {@link #blocks} that are numbers of states up to now. */
	void sortOut() {
		places.clear();
		count = 0;
		int last = NONE;
		int place = NONE;
		for (int i = 0; i < BLOCKS; i++) {
			int state = blocks[i];
			if (state != last) {
				last = state;
				place = placeOf(state);
			}
			blocks[i] = place;
		}
	}

	private int placeOf(int state) {
		int place = places.putIfAbsent(state, count);
		if (place != NONE) {
			return place;
		}
		if (count == states.length) {
			states = Arrays.copyOf(states, 2 * count);
		}
		states[count] = state;
		return count++;
	}
}
