package de.raindancer118.damascium.world;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Arrays;
import java.util.function.LongToIntFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

/**
 * Keeps track of which chunks are close enough to a player to be loaded. These fill a square around every chunk with players in it, and
 * when somebody moves, only the edges of the squares are new. Minecraft passes the distances on from chunk to chunk instead, which changes
 * thousands of them for every step. Theorem 29 of docs/proof/world.md.
 */
public final class PlayerReach {
	/** The largest view distance, in chunks. */
	public static final int MAX_DISTANCE = 128;
	/** Where Minecraft stops. */
	public static final int VANILLA_MAX_DISTANCE = 32;
	/** The distance to a player, or the reach of one, if there is none. */
	public static final int NOBODY = -1;

	/** Hears what an update changes: first all chunks that left, then the squares, then all chunks that came in. */
	public interface Listener {
		void chunkLeft(long chunk);

		/** @param squares a copy that never changes again */
		void squaresChanged(Squares squares);

		void chunkEntered(long chunk);
	}

	/** Implemented by {@code DistanceManager}. */
	public interface Keeper {
		/** @return the largest view distance that is possible here */
		int damascium$maxDistance();

		void damascium$viewDistanceChanged(ServerPlayer player);
	}

	/** Squares of chunks around center chunks. Two squares never have the same center. */
	public static final class Squares {
		private int[] xs = new int[8];
		private int[] zs = new int[8];
		/** How many chunks each square goes on from its center to every side. */
		private int[] reaches = new int[8];
		private int size;

		Squares() {}

		private Squares(Squares other) {
			xs = Arrays.copyOf(other.xs, other.size);
			zs = Arrays.copyOf(other.zs, other.size);
			reaches = Arrays.copyOf(other.reaches, other.size);
			size = other.size;
		}

		/** @return the distance to the nearest center whose square contains the chunk, or {@link #NOBODY} */
		int distance(long chunk) {
			int x = ChunkPos.getX(chunk);
			int z = ChunkPos.getZ(chunk);
			int least = Integer.MAX_VALUE;
			for (int i = 0; i < size; i++) {
				int distance = distance(x - xs[i], z - zs[i]);
				if (distance <= reaches[i] && distance < least) {
					least = distance;
				}
			}
			return least == Integer.MAX_VALUE ? NOBODY : least;
		}

		boolean contains(int x, int z) {
			for (int i = 0; i < size; i++) {
				if (distance(x - xs[i], z - zs[i]) <= reaches[i]) {
					return true;
				}
			}
			return false;
		}

		/** Replaces the content by all squares that have a chunk in common with the given one. */
		void setOverlapping(Squares all, int x, int z, int reach) {
			size = 0;
			for (int i = 0; i < all.size; i++) {
				if (distance(x - all.xs[i], z - all.zs[i]) <= reach + all.reaches[i]) {
					add(all.xs[i], all.zs[i], all.reaches[i]);
				}
			}
		}

		void add(int x, int z, int reach) {
			if (size == xs.length) {
				xs = Arrays.copyOf(xs, 2 * size);
				zs = Arrays.copyOf(zs, 2 * size);
				reaches = Arrays.copyOf(reaches, 2 * size);
			}
			xs[size] = x;
			zs[size] = z;
			reaches[size++] = reach;
		}

		/** Puts the last square into the place of the removed one. */
		private void removeSwappingLast(int i) {
			size--;
			xs[i] = xs[size];
			zs[i] = zs[size];
			reaches[i] = reaches[size];
		}

		/** @return the index of the square that has the most chunks in common with the given one, or -1 */
		int mostOverlapping(int x, int z, int reach) {
			int best = -1;
			long mostShared = 0;
			for (int i = 0; i < size; i++) {
				long sharedX = Math.min(x + reach, xs[i] + reaches[i]) - Math.max(x - reach, xs[i] - reaches[i]) + 1;
				long sharedZ = Math.min(z + reach, zs[i] + reaches[i]) - Math.max(z - reach, zs[i] - reaches[i]) + 1;
				if (sharedX * sharedZ > mostShared) {
					mostShared = sharedX * sharedZ;
					best = i;
				}
			}
			return best;
		}

		private static int distance(int x, int z) {
			return Math.max(Math.abs(x), Math.abs(z));
		}
	}

	/** Gets chunks by their coordinates, without an object for each. */
	private interface ChunkConsumer {
		void accept(int x, int z);
	}

	/** What the listener knows. */
	private final Squares squares = new Squares();
	private final Long2IntOpenHashMap indexByCenter = new Long2IntOpenHashMap();
	/** Centers whose reach may have changed since the last update. */
	private final LongSet changedPlaces = new LongOpenHashSet();
	/** Scratch memory of {@link #forEachAdded}. */
	private final Squares overlapping = new Squares();

	public PlayerReach() {
		indexByCenter.defaultReturnValue(-1);
	}

	/** @param place a chunk with other players in it than before, or with players that see another distance now */
	public void markChanged(long place) {
		changedPlaces.add(place);
	}

	public void markAllChanged() {
		changedPlaces.addAll(indexByCenter.keySet());
	}

	/** @return whether somebody was close enough to this chunk at the last update */
	public boolean contains(long chunk) {
		return squares.contains(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
	}

	/** @param reachAt how far whoever is in this chunk sees, or {@link #NOBODY} */
	public void update(LongToIntFunction reachAt, Listener listener) {
		if (changedPlaces.isEmpty()) {
			return;
		}
		// The same centers in the same order, with the old and the new reach
		var before = new Squares();
		var after = new Squares();
		for (var places = changedPlaces.iterator(); places.hasNext();) {
			long place = places.nextLong();
			int index = indexByCenter.get(place);
			int oldReach = index < 0 ? NOBODY : squares.reaches[index];
			int newReach = reachAt.applyAsInt(place);
			if (oldReach != newReach) {
				before.add(ChunkPos.getX(place), ChunkPos.getZ(place), oldReach);
				after.add(ChunkPos.getX(place), ChunkPos.getZ(place), newReach);
			}
		}
		changedPlaces.clear();
		if (after.size == 0) {
			return;
		}
		var entered = new LongArrayList();
		forEachAdded(before, after, (x, z) -> entered.add(pack(x, z)));
		for (int i = 0; i < after.size; i++) {
			setReach(pack(after.xs[i], after.zs[i]), after.reaches[i]);
		}
		forEachAdded(after, before, (x, z) -> listener.chunkLeft(pack(x, z)));
		listener.squaresChanged(new Squares(squares));
		for (int i = 0; i < entered.size(); i++) {
			listener.chunkEntered(entered.getLong(i));
		}
	}

	private void setReach(long place, int reach) {
		int index = indexByCenter.get(place);
		if (index >= 0 && reach != NOBODY) {
			squares.reaches[index] = reach;
		} else if (index >= 0) {
			indexByCenter.remove(place);
			squares.removeSwappingLast(index);
			if (index < squares.size) {
				indexByCenter.put(pack(squares.xs[index], squares.zs[index]), index);
			}
		} else if (reach != NOBODY) {
			indexByCenter.put(place, squares.size);
			squares.add(ChunkPos.getX(place), ChunkPos.getZ(place), reach);
		}
	}

	/**
	 * Names every chunk once that is in one of the squares that grow from one state to the other, unless it is in one of {@link #squares}.
	 *
	 * @param from the same centers as {@code to}, in the same order
	 */
	private void forEachAdded(Squares from, Squares to, ChunkConsumer action) {
		for (int i = 0; i < to.size; i++) {
			int x = to.xs[i];
			int z = to.zs[i];
			int reach = to.reaches[i];
			if (reach <= from.reaches[i]) {
				continue;
			}
			overlapping.setOverlapping(squares, x, z, reach);
			// The chunks of the growing squares before this one have been named already
			for (int k = 0; k < i; k++) {
				if (to.reaches[k] > from.reaches[k]) {
					overlapping.add(to.xs[k], to.zs[k], to.reaches[k]);
				}
			}
			// Nearly always one square covers all but an edge. Its part of each row can be left out without asking chunk by chunk
			int best = overlapping.mostOverlapping(x, z, reach);
			for (int rowX = x - reach; rowX <= x + reach; rowX++) {
				if (best >= 0 && Math.abs(rowX - overlapping.xs[best]) <= overlapping.reaches[best]) {
					int coveredFrom = overlapping.zs[best] - overlapping.reaches[best];
					int coveredTo = overlapping.zs[best] + overlapping.reaches[best];
					forEachUncovered(rowX, z - reach, Math.min(z + reach, coveredFrom - 1), action);
					forEachUncovered(rowX, Math.max(z - reach, coveredTo + 1), z + reach, action);
				} else {
					forEachUncovered(rowX, z - reach, z + reach, action);
				}
			}
		}
	}

	private void forEachUncovered(int x, int fromZ, int toZ, ChunkConsumer action) {
		for (int z = fromZ; z <= toZ; z++) {
			if (!overlapping.contains(x, z)) {
				action.accept(x, z);
			}
		}
	}

	/** Like {@link ChunkPos#getX} reads it. The method for it has another name in every other version of Minecraft. */
	private static long pack(int x, int z) {
		return Integer.toUnsignedLong(x) | (long) z << 32;
	}
}
