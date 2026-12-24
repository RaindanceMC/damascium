package de.raindancer118.damascium.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The chunks that tick, in the order in which Minecraft would find them among all others. See docs/proof/world.md, theorem 19.
 *
 * @param <M> what is on it
 * @param <T> what somebody wants to know of it
 */
public final class TickingChunks<M, T> {
	/** Something that remembers its number. */
	public interface Member {
		void damascium$number(long number);

		/** Everybody has heard what is new here. */
		void damascium$isOld();
	}

	/** Whoever has one. */
	public interface Keeper<M, T> {
		TickingChunks<M, T> damascium$roster();
	}

	private record Entry<M>(long number, int x, int z, M member) {
	}

	private final Function<M, T> find;
	private final List<Entry<M>> newcomers = new ArrayList<>();
	private long[] numbers = new long[64];
	private int[] xs = new int[64];
	private int[] zs = new int[64];
	/** Null for those who left. */
	private Object[] members = new Object[64];
	/** Null as long as there is nothing to find. Stays until the next call. */
	private Object[] found = new Object[64];
	private int size;
	private boolean hasGaps;
	/** What the last call gave, and where they are. */
	private ArrayList<T> ready = new ArrayList<>();
	private int[] readyXs = {};
	private int[] readyZs = {};
	private boolean isOld;
	/** Somebody has nothing to find yet. */
	private boolean isWaiting;
	/** Numbers of those with something new. */
	private long[] news = new long[64];
	private int newsCount;

	/** @param find gives null until it is ready. From then on its answer stays the same until the member leaves */
	public TickingChunks(Function<M, T> find) {
		this.find = find;
	}

	/** @param number says who is first */
	public void enter(long number, int x, int z, M member) {
		newcomers.add(new Entry<>(number, x, z, member));
	}

	public void leave(long number) {
		int at = Arrays.binarySearch(numbers, 0, size, number);
		// Whoever left and came back since the last call is only among the newcomers
		if (at < 0 || members[at] == null) {
			newcomers.removeIf(entry -> entry.number == number);
			return;
		}
		members[at] = null;
		hasGaps = true;
	}

	/** Something is new at a member. */
	public void tell(long number) {
		if (newsCount == news.length) {
			news = Arrays.copyOf(news, 2 * newsCount);
		}
		news[newsCount++] = number;
	}

	/** Goes through those of the last call that have something new, in the same order. Others are kept until they are ready. */
	@SuppressWarnings("unchecked")
	public void forNews(Consumer<T> action) {
		var now = Arrays.copyOf(news, newsCount);
		newsCount = 0;
		Arrays.sort(now);
		for (int i = 0; i < now.length; i++) {
			long number = now[i];
			// Whoever left and came back in between may have told twice
			if (i > 0 && now[i - 1] == number) {
				continue;
			}
			int at = Arrays.binarySearch(numbers, 0, size, number);
			if (at >= 0 && found[at] != null) {
				action.accept((T) found[at]);
			} else if (at >= 0 && members[at] != null || newcomers.stream().anyMatch(entry -> entry.number == number)) {
				tell(number);
			}
		}
	}

	/** @return the same list again if it still holds. Whoever changes it has to {@link #spoil()} it */
	@SuppressWarnings("unchecked")
	public ArrayList<T> call() {
		if (hasGaps) {
			closeGaps();
		}
		if (!newcomers.isEmpty()) {
			seat();
		}
		if (isWaiting) {
			isWaiting = false;
			for (int i = 0; i < size; i++) {
				if (found[i] == null) {
					found[i] = find.apply((M) members[i]);
					isOld |= found[i] != null;
					isWaiting |= found[i] == null;
				}
			}
		}
		if (isOld) {
			collect();
		}
		return ready;
	}

	public void spoil() {
		isOld = true;
	}

	/** The chunks of the last call are here. */
	public int[] xs() {
		return readyXs;
	}

	public int[] zs() {
		return readyZs;
	}

	@SuppressWarnings("unchecked")
	private void collect() {
		ready = new ArrayList<>(size);
		if (readyXs.length < size) {
			readyXs = new int[numbers.length];
			readyZs = new int[numbers.length];
		}
		for (int i = 0; i < size; i++) {
			if (found[i] != null) {
				readyXs[ready.size()] = xs[i];
				readyZs[ready.size()] = zs[i];
				ready.add((T) found[i]);
			}
		}
		isOld = false;
	}

	private void closeGaps() {
		int kept = 0;
		for (int i = 0; i < size; i++) {
			if (members[i] != null) {
				put(kept++, numbers[i], xs[i], zs[i], members[i], found[i]);
			}
		}
		Arrays.fill(members, kept, size, null);
		Arrays.fill(found, kept, size, null);
		size = kept;
		hasGaps = false;
		isOld = true;
	}

	/** From the back, so nobody has to move twice. */
	private void seat() {
		newcomers.sort(Comparator.comparingLong(Entry::number));
		int all = size + newcomers.size();
		if (all > numbers.length) {
			int room = Math.max(all, 2 * numbers.length);
			numbers = Arrays.copyOf(numbers, room);
			xs = Arrays.copyOf(xs, room);
			zs = Arrays.copyOf(zs, room);
			members = Arrays.copyOf(members, room);
			found = Arrays.copyOf(found, room);
		}
		int old = size - 1;
		int to = all - 1;
		for (int i = newcomers.size() - 1; i >= 0; i--) {
			var entry = newcomers.get(i);
			for (; old >= 0 && numbers[old] > entry.number; old--) {
				put(to--, numbers[old], xs[old], zs[old], members[old], found[old]);
			}
			put(to--, entry.number, entry.x, entry.z, entry.member, null);
		}
		size = all;
		newcomers.clear();
		isWaiting = true;
	}

	private void put(int at, long number, int x, int z, Object member, Object what) {
		numbers[at] = number;
		xs[at] = x;
		zs[at] = z;
		members[at] = member;
		found[at] = what;
	}
}
