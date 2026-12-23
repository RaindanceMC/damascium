package de.raindancer118.damascium.world;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** Saves what has changed once the tick is over, and lets a search that has seen everything rest for a few ticks. See docs/proof/world.md, theorems 17 and 28. */
public final class Pause {
	static final int TICKS = 4;
	/** With more chunks than that for each tick, the rest is longer. */
	static final int EACH_TICK = 1000;
	/** As many as Minecraft saves at most. */
	static final int CHUNKS = 20;

	private int left;
	private boolean isDue;

	/** Once in every tick that would have searched. */
	public void tick() {
		isDue = left == 0;
		if (!isDue) {
			left--;
		}
	}

	/** @param save returns whether there was something to save */
	public <T> void search(Iterable<T> chunks, Predicate<T> save, BooleanSupplier hasTime) {
		if (!isDue) {
			return;
		}
		isDue = false;
		int seen = 0;
		var rest = chunks.iterator();
		for (int saved = 0; saved < CHUNKS && hasTime.getAsBoolean() && rest.hasNext(); seen++) {
			if (save.test(rest.next())) {
				saved++;
			}
		}
		if (!rest.hasNext()) {
			left = Math.max(TICKS, seen / EACH_TICK);
		}
	}

	/** A {@code ChunkMap}. */
	public interface Saving {
		void damascium$saveChanged(BooleanSupplier hasTime);
	}
}
