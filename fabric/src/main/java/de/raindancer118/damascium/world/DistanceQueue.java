package de.raindancer118.damascium.world;

import com.mojang.datafixers.util.Either;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.server.level.ChunkTaskPriorityQueue;
import net.minecraft.world.level.ChunkPos;

/**
 * Minecraft's queue of chunk tasks by distance, with room for larger distances. It remembers the level at which each chunk waits, where
 * Minecraft searches all levels whenever a chunk moves or leaves. Used only by the thread of the queue, apart from {@link #hasWork}.
 * Theorem
 * 29 of docs/proof/world.md.
 */
public final class DistanceQueue<T> extends ChunkTaskPriorityQueue<T> {
	private static final int LEVELS = PlayerReach.MAX_DISTANCE + 1;

	private final List<Long2ObjectLinkedOpenHashMap<List<Optional<T>>>> tasksByLevel = new ArrayList<>();
	/** -1 for chunks that do not wait. */
	private final Long2IntOpenHashMap levelByChunk = new Long2IntOpenHashMap();
	/** No level below this one has tasks. */
	private volatile int lowestLevel = LEVELS;

	public DistanceQueue(String name, int maxTasks) {
		super(name, maxTasks);
		for (int i = 0; i < LEVELS; i++) {
			tasksByLevel.add(new Long2ObjectLinkedOpenHashMap<>());
		}
		levelByChunk.defaultReturnValue(-1);
	}

	/** Moves every waiting chunk to its distance from the players. */
	void updateLevels(PlayerReach.Squares squares) {
		for (var entries = levelByChunk.long2IntEntrySet().fastIterator(); entries.hasNext();) {
			var entry = entries.next();
			long chunk = entry.getLongKey();
			int level = squares.distance(chunk);
			// A chunk outside of all squares is about to be released
			if (level != PlayerReach.NOBODY && level != entry.getIntValue()) {
				tasksByLevel.get(level).put(chunk, tasksByLevel.get(entry.getIntValue()).remove(chunk));
				entry.setValue(level);
				lowestLevel = Math.min(lowestLevel, level);
			}
		}
		skipEmptyLevels();
	}

	private void move(long chunk, int to) {
		int from = levelByChunk.get(chunk);
		if (from >= 0 && from != to) {
			tasksByLevel.get(to).put(chunk, tasksByLevel.get(from).remove(chunk));
			levelByChunk.put(chunk, to);
			lowestLevel = Math.min(lowestLevel, to);
		}
	}

	private void skipEmptyLevels() {
		int level = lowestLevel;
		while (level < LEVELS && tasksByLevel.get(level).isEmpty()) {
			level++;
		}
		lowestLevel = level;
	}

	@Override
	protected void resortChunkTasks(int from, ChunkPos chunk, int to) {
		move(chunk.toLong(), Math.min(to, LEVELS - 1));
		skipEmptyLevels();
	}

	@Override
	protected void submit(Optional<T> task, long chunk, int level) {
		move(chunk, level);
		levelByChunk.put(chunk, level);
		tasksByLevel.get(level).computeIfAbsent(chunk, key -> new ArrayList<>(2)).add(task);
		lowestLevel = Math.min(lowestLevel, level);
	}

	@Override
	protected void release(long chunk, boolean dropsTasks) {
		int level = levelByChunk.get(chunk);
		if (level >= 0) {
			var tasks = tasksByLevel.get(level).get(chunk);
			if (dropsTasks) {
				tasks.clear();
			} else {
				tasks.removeIf(Optional::isEmpty);
			}
			if (tasks.isEmpty()) {
				tasksByLevel.get(level).remove(chunk);
				levelByChunk.remove(chunk);
				skipEmptyLevels();
			}
		}
		acquired.remove(chunk);
	}

	@Override
	public Stream<Either<T, Runnable>> pop() {
		skipEmptyLevels();
		if (acquired.size() >= maxTasks || !hasWork()) {
			return null;
		}
		var tasksByChunk = tasksByLevel.get(lowestLevel);
		long chunk = tasksByChunk.firstLongKey();
		var tasks = tasksByChunk.removeFirst();
		levelByChunk.remove(chunk);
		skipEmptyLevels();
		return tasks.stream()
				.map(task -> task.<Either<T, Runnable>>map(Either::left).orElseGet(() -> Either.right(() -> acquired.add(chunk))));
	}

	@Override
	public boolean hasWork() {
		return lowestLevel < LEVELS;
	}

	/** @return the level at which this chunk waits, or -1 if it does not */
	int levelOf(long chunk) {
		return levelByChunk.get(chunk);
	}
}
