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
 * Which chunks are close enough to a player to be loaded. Somebody is at the middle of each square, and when they move, only the edges are
 * new.
 * See docs/proof/world.md, theorem 29.
 */
public final class PlayerReach {
	/** How far players can see at most, in chunks. Minecraft stops at {@link #MINECRAFTS}. */
	public static final int MOST = 128;
	public static final int MINECRAFTS = 32;
	/** Nobody is there. */
	public static final int NOBODY = -1;

	/** What becomes of a chunk. */
	public interface Turn {
		void leave(long chunk);

		/** @param squares as they are now. They never change again */
		void moved(Squares squares);

		void enter(long chunk);
	}

	/** A {@code DistanceManager}. */
	public interface Keeper {
		/** How far players can see at most here. */
		int damascium$most();

		/** This player may see another distance now. */
		void damascium$look(ServerPlayer player);
	}

	/** Squares around places. */
	public static final class Squares {
		private int[] xs = new int[8], zs = new int[8], reaches = new int[8];
		private int size;

		Squares() {}

		private Squares(Squares other) {
			xs = Arrays.copyOf(other.xs, other.size);
			zs = Arrays.copyOf(other.zs, other.size);
			reaches = Arrays.copyOf(other.reaches, other.size);
			size = other.size;
		}

		/** @return how far away the next middle of a square is that this chunk is in, or {@link #NOBODY} */
		int level(long chunk) {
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

		/** Only the squares that have something in common with this one. */
		void near(Squares all, int x, int z, int reach) {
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

		private void removeByLast(int i) {
			size--;
			xs[i] = xs[size];
			zs[i] = zs[size];
			reaches[i] = reaches[size];
		}

		/** @return the square that has the most in common with this one, or -1 */
		int best(int x, int z, int reach) {
			int best = -1;
			long most = 0;
			for (int i = 0; i < size; i++) {
				long wide = Math.min(x + reach, xs[i] + reaches[i]) - Math.max(x - reach, xs[i] - reaches[i]) + 1;
				long high = Math.min(z + reach, zs[i] + reaches[i]) - Math.max(z - reach, zs[i] - reaches[i]) + 1;
				if (wide * high > most) {
					most = wide * high;
					best = i;
				}
			}
			return best;
		}

		private static int distance(int x, int z) {
			return Math.max(Math.abs(x), Math.abs(z));
		}
	}

	private interface Found {
		void accept(int x, int z);
	}

	/** Like what has been told to the outside. */
	private final Squares squares = new Squares();
	private final Squares near = new Squares();
	/** Which square has its middle where. */
	private final Long2IntOpenHashMap at = new Long2IntOpenHashMap();
	private final LongSet touched = new LongOpenHashSet();

	public PlayerReach() {
		at.defaultReturnValue(-1);
	}

	/** Something may be different at this place: who is there or how far they see. */
	public void touch(long place) {
		touched.add(place);
	}

	/** Everybody sees another distance now. */
	public void touchAll() {
		touched.addAll(at.keySet());
	}

	/** @return whether somebody was close enough to this chunk at the last update */
	public boolean contains(long chunk) {
		return squares.contains(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
	}

	/** @param reach how far whoever is at this place sees, or {@link #NOBODY} */
	public void update(LongToIntFunction reach, Turn turn) {
		if (touched.isEmpty()) {
			return;
		}
		var before = new Squares();
		var after = new Squares();
		for (var places = touched.iterator(); places.hasNext();) {
			long place = places.nextLong();
			int i = at.get(place);
			int was = i < 0 ? NOBODY : squares.reaches[i];
			int is = reach.applyAsInt(place);
			if (was != is) {
				before.add(ChunkPos.getX(place), ChunkPos.getZ(place), was);
				after.add(ChunkPos.getX(place), ChunkPos.getZ(place), is);
			}
		}
		touched.clear();
		if (after.size == 0) {
			return;
		}
		var entered = new LongArrayList();
		findNew(before, after, (x, z) -> entered.add(ChunkPos.asLong(x, z)));
		for (int i = 0; i < after.size; i++) {
			set(ChunkPos.asLong(after.xs[i], after.zs[i]), after.reaches[i]);
		}
		findNew(after, before, (x, z) -> turn.leave(ChunkPos.asLong(x, z)));
		turn.moved(new Squares(squares));
		for (int i = 0; i < entered.size(); i++) {
			turn.enter(entered.getLong(i));
		}
	}

	private void set(long place, int reach) {
		int i = at.get(place);
		if (i >= 0 && reach != NOBODY) {
			squares.reaches[i] = reach;
		} else if (i >= 0) {
			at.remove(place);
			squares.removeByLast(i);
			if (i < squares.size) {
				at.put(ChunkPos.asLong(squares.xs[i], squares.zs[i]), i);
			}
		} else if (reach != NOBODY) {
			at.put(place, squares.size);
			squares.add(ChunkPos.getX(place), ChunkPos.getZ(place), reach);
		}
	}

	/** Everything in the squares that grow from one to the other, as long as it is in none of {@link #squares}. */
	private void findNew(Squares from, Squares to, Found found) {
		for (int i = 0; i < to.size; i++) {
			int x = to.xs[i];
			int z = to.zs[i];
			int reach = to.reaches[i];
			if (reach <= from.reaches[i]) {
				continue;
			}
			near.near(squares, x, z, reach);
			// Those before have told about theirs already
			for (int k = 0; k < i; k++) {
				if (to.reaches[k] > from.reaches[k]) {
					near.add(to.xs[k], to.zs[k], to.reaches[k]);
				}
			}
			int best = near.best(x, z, reach);
			for (int atX = x - reach; atX <= x + reach; atX++) {
				if (best >= 0 && Math.abs(atX - near.xs[best]) <= near.reaches[best]) {
					find(atX, z - reach, Math.min(z + reach, near.zs[best] - near.reaches[best] - 1), found);
					find(atX, Math.max(z - reach, near.zs[best] + near.reaches[best] + 1), z + reach, found);
				} else {
					find(atX, z - reach, z + reach, found);
				}
			}
		}
	}

	private void find(int x, int first, int last, Found found) {
		for (int z = first; z <= last; z++) {
			if (!near.contains(x, z)) {
				found.accept(x, z);
			}
		}
	}
}
