package de.raindancer118.damascium.ground;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.world.level.ChunkPos;

/** Does work at chunks of a world, much of it at the same time, but never where two would be too close to each other. For any thread. */
public final class Neighborhoods {
	/** Implemented by {@code ChunkMap}. */
	public interface Keeper {
		Neighborhoods damascium$neighborhoods();
	}

	/**
	 * How far from its center something changes chunks, and how far it looks at them. That is -1 for nothing at all, and 0 for only the
	 * chunk in the middle.
	 */
	public record Reach(int changes, int looks) {
		/** @return from which distance on neither of them changes anything that the other one looks at */
		int apart(Reach other) {
			return Math.max(changes + other.looks, looks + other.changes) + 1;
		}
	}

	/** Something to do. */
	private record Work(ChunkPos center, Reach reach, IntSupplier urgency, Runnable start) {
		boolean isInTheWayOf(Work other) {
			return center.getChessboardDistance(other.center) < reach.apart(other.reach);
		}
	}

	private final Executor threads;
	private final List<Work> busy = new ArrayList<>();
	private final List<Work> waiting = new ArrayList<>();

	public Neighborhoods(Executor threads) {
		this.threads = threads;
	}

	/**
	 * Begins as soon as there is nothing else in the way. Others only get their turn once the future of the work is finished.
	 * @param urgency asked again whenever there is a choice, less is more urgent
	 * @return the same that the work gives, or its failure
	 */
	public <T> CompletableFuture<T> run(ChunkPos center, Reach reach, IntSupplier urgency, Supplier<CompletableFuture<T>> work) {
		var result = new CompletableFuture<T>();
		var self = new Work[1];
		self[0] = new Work(center, reach, urgency, () -> threads.execute(() -> {
			CompletableFuture<T> future;
			try {
				future = work.get();
			} catch (Throwable failure) {
				future = CompletableFuture.failedFuture(failure);
			}
			future.whenComplete((value, failure) -> {
				// Whoever waits for the result may need the place next
				end(self[0]);
				if (failure == null) {
					result.complete(value);
				} else {
					result.completeExceptionally(failure);
				}
			});
		}));
		begin(self[0]);
		return result;
	}

	private void begin(Work work) {
		synchronized (this) {
			if (!isFree(work)) {
				waiting.add(work);
				return;
			}
			busy.add(work);
		}
		work.start.run();
	}

	private boolean isFree(Work work) {
		for (var other : busy) {
			if (other.isInTheWayOf(work)) {
				return false;
			}
		}
		return true;
	}

	private void end(Work work) {
		var next = new ArrayList<Work>();
		synchronized (this) {
			busy.remove(work);
			for (Work first; (first = mostUrgent(work)) != null;) {
				waiting.remove(first);
				busy.add(first);
				next.add(first);
			}
		}
		next.forEach(first -> first.start.run());
	}

	/** @return of those that somebody has just made room for, or null */
	private Work mostUrgent(Work gone) {
		Work first = null;
		for (var work : waiting) {
			if (gone.isInTheWayOf(work) && (first == null || work.urgency.getAsInt() < first.urgency.getAsInt()) && isFree(work)) {
				first = work;
			}
		}
		return first;
	}
}
