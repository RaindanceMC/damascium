package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/**
 * Finds the few chunks that are close enough to a player for mobs to appear and plants to grow, in the order in which Minecraft would come
 * to
 * them. Minecraft shuffles all ticking chunks and then asks each one, which takes long if the players see far. This class looks for the
 * close
 * ones first and only shuffles their indices, with the same random numbers. Theorem 33 of docs/proof/world.md.
 */
public final class LivingChunks {
	/** Minecraft's distance of 128 blocks. */
	private static final int MAX_DISTANCE_CHUNKS = 128 >> 4;

	/** Implemented by {@code DistanceManager}. */
	public interface Forcing {
		/** @return true if chunks may tick without a player. Only NeoForge has something like that */
		boolean damascium$hasForcedChunks();
	}

	/** Whether no other mod changes how Minecraft shuffles, or does something with chunks that do not live. */
	private static final class Vanilla {
		static final boolean IS_UNCHANGED = TickingRules.ARE_CHANGES_RELIABLE
				&& !ForeignMixins.isIn(Util.class, method -> method.getParameterCount() > 0 && method.getParameterTypes()[0] == List.class);
	}

	/** Scratch memory of both steps: first marks, negative for each chunk that may be close enough, then the shuffled indices. */
	private int[] scratch = {};
	/** Indices of the chunks that may be close enough, -1 for those that turned out to be too far away. */
	private int[] candidates = {};
	private int candidateCount;

	/**
	 * @param all the current list of {@code ticking}
	 * @return the chunks that live, shuffled, or null if Minecraft has to do it itself. Nothing has happened then
	 */
	public <T> List<T> shuffleLiving(List<T> all, TickingChunks<?, T> ticking, PlayerProximity proximity, RandomSource random) {
		if (!Vanilla.IS_UNCHANGED || !proximity.isDistanceUnchanged()) {
			return null;
		}
		findCandidates(all.size(), ticking.xs(), ticking.zs(), proximity.playerChunks());
		for (int i = 0; i < candidateCount; i++) {
			int index = candidates[i];
			if (!proximity.isPlayerNear(ticking.xs()[index], ticking.zs()[index])) {
				candidates[i] = -1;
			}
		}
		return shuffle(all, random);
	}

	/**
	 * Finds all chunks that are at most eight chunks away from one of the players.
	 *
	 * @param playerChunks x and z of the chunks with players, one after the other
	 */
	void findCandidates(int size, int[] xs, int[] zs, int[] playerChunks) {
		if (scratch.length < size) {
			scratch = new int[Math.max(size, 2 * scratch.length)];
			candidates = new int[scratch.length];
		}
		Arrays.fill(scratch, 0, size, 0);
		for (int i = 0; i < playerChunks.length; i += 2) {
			markNear(scratch, size, xs, zs, playerChunks[i], playerChunks[i + 1]);
		}
		candidateCount = 0;
		for (int i = 0; i < size; i++) {
			if (scratch[i] < 0) {
				candidates[candidateCount++] = i;
			}
		}
	}

	/** Has no branches, so that the JIT can compare eight chunks with one instruction. The sign bit is set if no difference is negative. */
	private static void markNear(int[] marks, int size, int[] xs, int[] zs, int x, int z) {
		for (int i = 0; i < size; i++) {
			int toX = xs[i] - x;
			int toZ = zs[i] - z;
			marks[i] |= ~(MAX_DISTANCE_CHUNKS + toX | MAX_DISTANCE_CHUNKS - toX | MAX_DISTANCE_CHUNKS + toZ | MAX_DISTANCE_CHUNKS - toZ);
		}
	}

	/** Shuffles like {@link Util#shuffle}, but in a list of numbers in which every chunk that is not a candidate is a zero. */
	<T> List<T> shuffle(List<T> all, RandomSource random) {
		int size = all.size();
		var order = scratch;
		Arrays.fill(order, 0, size, 0);
		for (int i = 0; i < candidateCount; i++) {
			if (candidates[i] >= 0) {
				order[candidates[i]] = candidates[i] + 1;
			}
		}
		if (random.getClass() == LegacyRandomSource.class) {
			shuffle(order, size, (LegacyRandomSource) random);
		} else {
			for (int i = size; i > 1; i--) {
				swap(order, i - 1, random.nextInt(i));
			}
		}
		var living = new ArrayList<T>(candidateCount);
		for (int i = 0; i < size; i++) {
			if (order[i] != 0) {
				living.add(all.get(order[i] - 1));
			}
		}
		return living;
	}

	/** Has {@link LegacyRandomSource#nextInt(int)} built in, so that the state stays in a register. */
	private static void shuffle(int[] order, int size, LegacyRandomSource random) {
		long before = random.seed.get();
		long state = before;
		for (int bound = size; bound > 1; bound--) {
			int index;
			if ((bound & bound - 1) == 0) {
				state = LegacyRandom.nextState(state);
				index = (int) ((long) bound * LegacyRandom.bits(state) >> 31);
			} else {
				int bits;
				do {
					state = LegacyRandom.nextState(state);
					bits = LegacyRandom.bits(state);
					index = bits % bound;
				} while (bits - index + (bound - 1) < 0);
			}
			swap(order, bound - 1, index);
		}
		LegacyRandom.advance(random, before, state);
	}

	private static void swap(int[] order, int first, int second) {
		int kept = order[first];
		order[first] = order[second];
		order[second] = kept;
	}
}
