package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.util.RandomSource;
import net.minecraft.util.ThreadingDetector;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/**
 * The chunks that live, in the order in which Minecraft comes to them after it has shuffled all that tick. See docs/proof/world.md, theorem
 * 33.
 */
public final class LivingChunks {
	/** Minecraft's distance of 128 blocks. */
	private static final int FAR = 128 >> 4;
	private static final long FACTOR = 25214903917L;
	private static final long MASK = (1L << 48) - 1;

	/** Whoever knows that chunks may tick without a player. Only NeoForge has something like that. */
	public interface Forcing {
		boolean damascium$forces();
	}

	private interface Shuffling extends Serializable {
		void shuffle(List<Object> list, RandomSource random);
	}

	/** Whether nobody else has a say in how Minecraft shuffles, or does something with chunks that do not live. */
	private static final class Theirs {
		static final boolean MINECRAFTS = TickingRules.ARE_NEWS_KNOWN
				&& !ForeignMixins.isIn(Util.class, method -> method.getParameterCount() > 0 && method.getParameterTypes()[0] == List.class);
	}

	/** Negative for those that may be close enough. */
	private int[] near = {};
	private int[] slots = {};
	private int found;

	/** @return null if Minecraft has to do it itself. Nothing has happened then */
	public <T> List<T> draw(List<T> all, TickingChunks<?, T> ticking, PlayerProximity close, RandomSource random) {
		if (!Theirs.MINECRAFTS || !close.isMinecrafts()) {
			return null;
		}
		look(all.size(), ticking.xs(), ticking.zs(), close.cells());
		for (int i = 0; i < found; i++) {
			int at = slots[i];
			if (!close.isAnybody(ticking.xs()[at], ticking.zs()[at])) {
				slots[i] = -1;
			}
		}
		return shuffle(all, random);
	}

	/**
	 * Finds all that are at most eight chunks away from any of these cells. The first loop has no branches, so the processor does eight at
	 * once.
	 */
	void look(int size, int[] xs, int[] zs, int[] cells) {
		if (near.length < size) {
			near = new int[Math.max(size, 2 * near.length)];
			slots = new int[near.length];
		}
		Arrays.fill(near, 0, size, 0);
		for (int k = 0; k < cells.length; k += 2) {
			mark(near, size, xs, zs, cells[k], cells[k + 1]);
		}
		found = 0;
		for (int i = 0; i < size; i++) {
			if (near[i] < 0) {
				slots[found++] = i;
			}
		}
	}

	private static void mark(int[] near, int size, int[] xs, int[] zs, int x, int z) {
		for (int i = 0; i < size; i++) {
			int toX = xs[i] - x;
			int toZ = zs[i] - z;
			near[i] |= ~(FAR + toX | FAR - toX | FAR + toZ | FAR - toZ);
		}
	}

	/** Shuffles like Minecraft does, but only the numbers of those that were found matter. All others are zero. */
	<T> List<T> shuffle(List<T> all, RandomSource random) {
		int size = all.size();
		var order = near;
		Arrays.fill(order, 0, size, 0);
		for (int i = 0; i < found; i++) {
			if (slots[i] >= 0) {
				order[slots[i]] = slots[i] + 1;
			}
		}
		if (random.getClass() == LegacyRandomSource.class) {
			shuffle(order, size, (LegacyRandomSource) random);
		} else {
			for (int i = size; i > 1; i--) {
				swap(order, i - 1, random.nextInt(i));
			}
		}
		var turns = new ArrayList<T>(found);
		for (int i = 0; i < size; i++) {
			if (order[i] != 0) {
				turns.add(all.get(order[i] - 1));
			}
		}
		return turns;
	}

	/** {@link LegacyRandomSource#nextInt(int)} without writing down the state after every number. */
	private static void shuffle(int[] order, int size, LegacyRandomSource random) {
		long before = random.seed.get();
		long state = before;
		for (int i = size; i > 1; i--) {
			int result;
			if ((i & i - 1) == 0) {
				state = state * FACTOR + 11 & MASK;
				result = (int) ((long) i * (int) (state >> 17) >> 31);
			} else {
				int any;
				do {
					state = state * FACTOR + 11 & MASK;
					any = (int) (state >> 17);
					result = any % i;
				} while (any - result + (i - 1) < 0);
			}
			swap(order, i - 1, result);
		}
		if (!random.seed.compareAndSet(before, state)) {
			throw ThreadingDetector.makeThreadingException("LegacyRandomSource", null);
		}
	}

	private static void swap(int[] order, int one, int other) {
		int kept = order[one];
		order[one] = order[other];
		order[other] = kept;
	}
}
