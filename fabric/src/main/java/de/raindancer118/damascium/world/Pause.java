package de.raindancer118.damascium.world;

import java.util.function.BooleanSupplier;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

/** Saves what has changed once the tick is over, a few chunks at a time, and rests for a few ticks when it has seen everything. See docs/proof/world.md, theorems 17 and 28. */
public final class Pause {
	static final int TICKS = 4;
	static final int EACH_TICK = 1000;
	/** As many as Minecraft saves at most. */
	static final int CHUNKS = 20;

	private int left;
	private boolean isDue;
	/** Null between two searches. */
	private long[] names;
	private int next;

	/** Once in every tick that would have searched. */
	public void tick() {
		isDue = left == 0;
		if (!isDue) {
			left--;
		}
	}

	/** @param save returns whether there was something to save. May get names of chunks that have gone since the search began */
	public void search(Supplier<long[]> chunks, LongPredicate save, BooleanSupplier hasTime) {
		if (!isDue || !hasTime.getAsBoolean()) {
			return;
		}
		isDue = false;
		if (names == null) {
			names = chunks.get();
			next = 0;
		}
		int end = Math.min(next + EACH_TICK, names.length);
		for (int saved = 0; saved < CHUNKS && next < end && hasTime.getAsBoolean();) {
			if (save.test(names[next++])) {
				saved++;
			}
		}
		if (next == names.length) {
			names = null;
			left = TICKS;
		}
	}

	/** A {@code ChunkMap}. */
	public interface Saving {
		void damascium$saveChanged(BooleanSupplier hasTime);
	}
}
