package de.raindancer118.damascium.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A list of the chunks that tick, in the order in which Minecraft would find them among all others. Minecraft goes through every chunk in
 * every tick for that, and most of them do not tick. It also remembers which ones have changed blocks or light that the players have to
 * hear of. Used only by the server thread. Theorem 19 of docs/proof/world.md.
 *
 * @param <M> the members of the list, in the game {@code ChunkHolder}
 * @param <T> what the list has for each member, in the game a pair of chunk and holder
 */
public final class TickingChunks<M, T> {
	/** Implemented by {@code ChunkHolder}. */
	public interface Member {
		/** @param number the place of this member in the order of all chunks */
		void damascium$setNumber(long number);

		/** Everybody has heard about the changes of this member. */
		void damascium$clearChanged();
	}

	/** Implemented by {@code ChunkMap}. */
	public interface Keeper<M, T> {
		TickingChunks<M, T> damascium$tickingChunks();
	}

	/** A chunk in the list, with its place and what the map of Minecraft has for it. */
	private record Entry<M>(long number, int x, int z, M member) {}

	private static final int INITIAL_CAPACITY = 64;

	private final Function<M, T> toValue;

	/** Members since the last call of {@link #list}, not yet sorted in. */
	private final List<Entry<M>> added = new ArrayList<>();
	/** All others, sorted by number. The arrays belong together. */
	private long[] numbers = new long[INITIAL_CAPACITY];
	private int[] xs = new int[INITIAL_CAPACITY];
	private int[] zs = new int[INITIAL_CAPACITY];
	/** Null for those that were removed. */
	private Object[] members = new Object[INITIAL_CAPACITY];
	/** Null as long as a member has no value yet. Those of removed members stay until the next call of {@link #list}. */
	private Object[] values = new Object[INITIAL_CAPACITY];
	private int size;
	private boolean hasGaps;
	/** Whether a member has no value yet. */
	private boolean hasPending;

	/** The result of the last call of {@link #list}, with the coordinates of its chunks. */
	private ArrayList<T> current = new ArrayList<>();
	private int[] currentXs = {};
	private int[] currentZs = {};
	private boolean isStale;

	/** Numbers of the members with changes, in any order. */
	private long[] changed = new long[INITIAL_CAPACITY];
	private int changedCount;

	/** @param toValue gives null until the member is ready. From then on its answer stays the same until the member is removed */
	public TickingChunks(Function<M, T> toValue) {
		this.toValue = toValue;
	}

	/** @param number decides about the place in the list */
	public void add(long number, int x, int z, M member) {
		added.add(new Entry<>(number, x, z, member));
	}

	public void remove(long number) {
		int index = Arrays.binarySearch(numbers, 0, size, number);
		// A member that was removed and added again since the last call is only among the added ones
		if (index < 0 || members[index] == null) {
			added.removeIf(entry -> entry.number == number);
			return;
		}
		members[index] = null;
		hasGaps = true;
	}

	public void markChanged(long number) {
		if (changedCount == changed.length) {
			changed = Arrays.copyOf(changed, 2 * changedCount);
		}
		changed[changedCount++] = number;
	}

	/**
	 * Goes through the changed members of the last {@link #list} in the same order. Those that have no value yet are kept until they do.
	 */
	@SuppressWarnings("unchecked")
	public void forEachChanged(Consumer<T> action) {
		var sorted = Arrays.copyOf(changed, changedCount);
		changedCount = 0;
		Arrays.sort(sorted);
		for (int i = 0; i < sorted.length; i++) {
			long number = sorted[i];
			// A member that was removed and added again in between may have been marked twice
			if (i > 0 && sorted[i - 1] == number) {
				continue;
			}
			int index = Arrays.binarySearch(numbers, 0, size, number);
			if (index >= 0 && values[index] != null) {
				action.accept((T) values[index]);
			} else if (index >= 0 && members[index] != null || added.stream().anyMatch(entry -> entry.number == number)) {
				markChanged(number);
			}
		}
	}

	/**
	 * @return the values of all members. The same list again if it is still right, so whoever changes it has to call {@link #invalidate}
	 */
	@SuppressWarnings("unchecked")
	public ArrayList<T> list() {
		if (hasGaps) {
			closeGaps();
		}
		if (!added.isEmpty()) {
			mergeAdded();
		}
		if (hasPending) {
			hasPending = false;
			for (int i = 0; i < size; i++) {
				if (values[i] == null) {
					values[i] = toValue.apply((M) members[i]);
					isStale |= values[i] != null;
					hasPending |= values[i] == null;
				}
			}
		}
		if (isStale) {
			rebuild();
		}
		return current;
	}

	public void invalidate() {
		isStale = true;
	}

	/** @return the x coordinates of the chunks in the last {@link #list}. The array may be longer */
	public int[] xs() {
		return currentXs;
	}

	/** @return the z coordinates, see {@link #xs} */
	public int[] zs() {
		return currentZs;
	}

	@SuppressWarnings("unchecked")
	private void rebuild() {
		current = new ArrayList<>(size);
		if (currentXs.length < size) {
			currentXs = new int[numbers.length];
			currentZs = new int[numbers.length];
		}
		for (int i = 0; i < size; i++) {
			if (values[i] != null) {
				currentXs[current.size()] = xs[i];
				currentZs[current.size()] = zs[i];
				current.add((T) values[i]);
			}
		}
		isStale = false;
	}

	private void closeGaps() {
		int kept = 0;
		for (int i = 0; i < size; i++) {
			if (members[i] != null) {
				set(kept++, numbers[i], xs[i], zs[i], members[i], values[i]);
			}
		}
		Arrays.fill(members, kept, size, null);
		Arrays.fill(values, kept, size, null);
		size = kept;
		hasGaps = false;
		isStale = true;
	}

	/** Merges two sorted lists in place. Starts at the end, so that every member moves only once. */
	private void mergeAdded() {
		added.sort(Comparator.comparingLong(Entry::number));
		int newSize = size + added.size();
		ensureCapacity(newSize);
		int from = size - 1;
		int to = newSize - 1;
		for (int i = added.size() - 1; i >= 0; i--) {
			var entry = added.get(i);
			for (; from >= 0 && numbers[from] > entry.number; from--) {
				set(to--, numbers[from], xs[from], zs[from], members[from], values[from]);
			}
			set(to--, entry.number, entry.x, entry.z, entry.member, null);
		}
		size = newSize;
		added.clear();
		hasPending = true;
	}

	private void ensureCapacity(int needed) {
		if (needed > numbers.length) {
			int capacity = Math.max(needed, 2 * numbers.length);
			numbers = Arrays.copyOf(numbers, capacity);
			xs = Arrays.copyOf(xs, capacity);
			zs = Arrays.copyOf(zs, capacity);
			members = Arrays.copyOf(members, capacity);
			values = Arrays.copyOf(values, capacity);
		}
	}

	private void set(int index, long number, int x, int z, Object member, Object value) {
		numbers[index] = number;
		xs[index] = x;
		zs[index] = z;
		members[index] = member;
		values[index] = value;
	}
}
