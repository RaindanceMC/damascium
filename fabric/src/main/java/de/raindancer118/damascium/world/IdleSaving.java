package de.raindancer118.damascium.world;

import java.util.function.BooleanSupplier;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

/**
 * Saves chunks that have changed once the tick is over, a few at a time. Minecraft looks at all chunks in every tick with time left, which
 * uses up all of that time if there are many. One search is spread over several ticks here, and after it has seen every chunk it rests for
 * a
 * few ticks. Theorems 17 and 28 of docs/proof/world.md.
 */
public final class IdleSaving {
	static final int REST_TICKS = 4;
	static final int MAX_SEARCHED_PER_TICK = 1000;
	/** As many as Minecraft saves at most. */
	static final int MAX_SAVED_PER_TICK = 20;
	/** After so many ticks in a row that took too long, the search runs all the same. */
	static final int MAX_LATE_TICKS = 5;

	/** Implemented by {@code ChunkMap}. */
	public interface Saving {
		/** @param hasTime whether the next tick is not due yet */
		void damascium$saveChanged(BooleanSupplier hasTime);
	}

	private int restTicks;
	private int lateTicks;
	private boolean isDue;
	/** The positions of all chunks when the search began. Null between two searches. */
	private long[] keys;
	private int next;

	/**
	 * Is called once in every tick.
	 *
	 * @param hasTime whether Minecraft would search now, in the middle of the tick
	 */
	public void tick(boolean hasTime) {
		isDue = restTicks == 0 && hasTime;
		if (restTicks > 0) {
			restTicks--;
		}
	}

	/**
	 * Is called after the tick and continues the search if it is due.
	 *
	 * @param chunks the positions of all chunks, asked for at the beginning of a search
	 * @param saveIfChanged returns whether there was something to save. May get positions of chunks that have gone in the meantime
	 */
	public void saveChanged(Supplier<long[]> chunks, LongPredicate saveIfChanged, BooleanSupplier hasTime) {
		if (!isDue) {
			return;
		}
		isDue = false;
		boolean isLate = !hasTime.getAsBoolean();
		if (isLate && ++lateTicks < MAX_LATE_TICKS) {
			return;
		}
		lateTicks = 0;
		if (keys == null) {
			keys = chunks.get();
			next = 0;
		}
		int end = Math.min(next + MAX_SEARCHED_PER_TICK, keys.length);
		int saved = 0;
		while (saved < MAX_SAVED_PER_TICK && next < end && (isLate || hasTime.getAsBoolean())) {
			if (saveIfChanged.test(keys[next++])) {
				saved++;
			}
		}
		if (next == keys.length) {
			keys = null;
			restTicks = REST_TICKS;
		}
	}
}
