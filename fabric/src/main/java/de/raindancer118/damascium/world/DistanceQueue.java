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
 * Minecraft's queue of chunks by distance, for more distances, and it knows where each chunk is instead of looking for it at every
 * distance. See docs/proof/world.md, theorem 29.
 */
public final class DistanceQueue<T> extends ChunkTaskPriorityQueue<T> {
	private static final int COUNT = PlayerReach.MOST + 1;

	private final List<Long2ObjectLinkedOpenHashMap<List<Optional<T>>>> rings = new ArrayList<>();
	private final Long2IntOpenHashMap levels = new Long2IntOpenHashMap();
	private volatile int first = COUNT;

	public DistanceQueue(String name, int most) {
		super(name, most);
		for (int i = 0; i < COUNT; i++) {
			rings.add(new Long2ObjectLinkedOpenHashMap<>());
		}
		levels.defaultReturnValue(-1);
	}

	/** Every chunk goes to where it belongs now. */
	void sort(PlayerReach.Squares squares) {
		for (var entries = levels.long2IntEntrySet().fastIterator(); entries.hasNext();) {
			var entry = entries.next();
			int level = squares.level(entry.getLongKey());
			// Whoever is in no square any more is about to be released
			if (level != PlayerReach.NOBODY && level != entry.getIntValue()) {
				rings.get(level).put(entry.getLongKey(), rings.get(entry.getIntValue()).remove(entry.getLongKey()));
				entry.setValue(level);
				first = Math.min(first, level);
			}
		}
		skipEmpty();
	}

	private void move(long chunk, int to) {
		int from = levels.get(chunk);
		if (from >= 0 && from != to) {
			rings.get(to).put(chunk, rings.get(from).remove(chunk));
			levels.put(chunk, to);
			first = Math.min(first, to);
		}
	}

	private void skipEmpty() {
		int next = first;
		while (next < COUNT && rings.get(next).isEmpty()) {
			next++;
		}
		first = next;
	}

	@Override
	protected void resortChunkTasks(int from, ChunkPos chunk, int to) {
		move(chunk.toLong(), Math.min(to, COUNT - 1));
		skipEmpty();
	}

	@Override
	protected void submit(Optional<T> task, long chunk, int level) {
		move(chunk, level);
		levels.put(chunk, level);
		rings.get(level).computeIfAbsent(chunk, any -> new ArrayList<>(2)).add(task);
		first = Math.min(first, level);
	}

	@Override
	protected void release(long chunk, boolean all) {
		int level = levels.get(chunk);
		if (level >= 0) {
			var tasks = rings.get(level).get(chunk);
			if (all) {
				tasks.clear();
			} else {
				tasks.removeIf(Optional::isEmpty);
			}
			if (tasks.isEmpty()) {
				rings.get(level).remove(chunk);
				levels.remove(chunk);
				skipEmpty();
			}
		}
		acquired.remove(chunk);
	}

	@Override
	public Stream<Either<T, Runnable>> pop() {
		skipEmpty();
		if (acquired.size() >= maxTasks || !hasWork()) {
			return null;
		}
		var ring = rings.get(first);
		long chunk = ring.firstLongKey();
		var tasks = ring.removeFirst();
		levels.remove(chunk);
		skipEmpty();
		return tasks.stream()
				.map(task -> task.<Either<T, Runnable>>map(Either::left).orElseGet(() -> Either.right(() -> acquired.add(chunk))));
	}

	@Override
	public boolean hasWork() {
		return first < COUNT;
	}

	/** @return how far away this chunk is, or -1 if it does not wait */
	int level(long chunk) {
		return levels.get(chunk);
	}
}
