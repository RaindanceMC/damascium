package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.world.level.ChunkPos;

/**
 * Has the world of the player make the land where nobody has been yet, from the player outwards. It is the same land that the player finds
 * there later on, since it is stored like any other.
 */
final class Explorer {
	/** The world that makes the land. */
	interface Maker {
		/** @return false once it is about to close, and then nobody may ask for more */
		boolean isOpen();

		/** @return how many chunks may be on their way at the same time right now, 0 if there is no time for any */
		int mostAtOnce(ChunkPos player);

		/**
		 * Loads a chunk with its light, or makes it if nobody has been there.
		 *
		 * @param listener gets it on another thread, if nothing goes wrong
		 * @param end runs afterwards in any case
		 */
		void get(ChunkPos pos, Consumer<ChunkBlocks> listener, Runnable end);
	}

	/** The chunks of a tile that are on their way. They stay together, so that nobody has to look at it again after each of them. */
	private final class Batch {
		private final long tile;
		private final Consumer<List<ChunkBlocks>> listener;
		private final List<ChunkBlocks> chunks = new ArrayList<>();
		private int left;

		Batch(long tile, int count, Consumer<List<ChunkBlocks>> listener) {
			this.tile = tile;
			this.listener = listener;
			left = count;
		}

		synchronized void add(ChunkBlocks chunk) {
			chunks.add(chunk);
		}

		synchronized void end() {
			if (--left == 0) {
				asked.remove(tile);
				listener.accept(chunks);
			}
			onTheirWay.decrementAndGet();
		}
	}

	enum Progress {
		/** There is more to look at right now. */
		GOES_ON,
		/** Chunks are on their way, or the world is busy. */
		WAITS, DONE
	}

	private static final int CHUNKS = TileKey.SIDE / ChunkScan.SIDE;
	/** To know what is there, a tile has to be read from the disk. */
	private static final int MOST_LOOKED_AT = 16;
	/** After so many chunks it is time to look what is near now. */
	private static final int STEP = 8;

	private final Maker world;
	private final int tiles;
	private final AtomicInteger onTheirWay = new AtomicInteger();
	/** Tiles without any gap. */
	private final LongOpenHashSet complete = new LongOpenHashSet();
	/** Tiles that somebody has asked for. */
	private final Set<Long> asked = ConcurrentHashMap.newKeySet();
	private Rings rings;
	private ChunkPos center;

	Explorer(Maker world, int reach) {
		this.world = world;
		tiles = reach / TileKey.SIDE;
	}

	/**
	 * Asks for the next chunks if there is time for them. Always on the same thread.
	 *
	 * @param listener gets the chunks of a tile, on another thread. Those that nobody could make are missing
	 */
	Progress advance(ChunkPos player, Predicate<ChunkPos> isKnown, Consumer<List<ChunkBlocks>> listener) {
		if (!world.isOpen()) {
			return Progress.DONE;
		}
		if (center == null || center.getChessboardDistance(player) > STEP) {
			center = player;
			rings = new Rings(Math.floorDiv(player.x, CHUNKS), Math.floorDiv(player.z, CHUNKS), tiles);
		}
		int lookedAt = 0;
		int mostAtOnce = world.mostAtOnce(player);
		while (rings != null && onTheirWay.get() < mostAtOnce) {
			if (lookedAt == MOST_LOOKED_AT) {
				return Progress.GOES_ON;
			}
			long tile = rings.next();
			if (tile == Rings.END) {
				rings = null;
			} else if (TileKey.distance(tile, player.getMiddleBlockX(), player.getMiddleBlockZ()) < tiles * TileKey.SIDE
					&& !complete.contains(tile) && !asked.contains(tile)) {
				explore(tile, isKnown, listener);
				lookedAt++;
			}
		}
		return rings != null || onTheirWay.get() > 0 ? Progress.WAITS : Progress.DONE;
	}

	private void explore(long tile, Predicate<ChunkPos> isKnown, Consumer<List<ChunkBlocks>> listener) {
		var missing = IntStream.range(0, CHUNKS * CHUNKS)
				.mapToObj(i -> new ChunkPos(TileKey.x(tile) * CHUNKS + i % CHUNKS, TileKey.z(tile) * CHUNKS + i / CHUNKS))
				.filter(isKnown.negate()).toList();
		if (missing.isEmpty()) {
			complete.add(tile);
			return;
		}
		asked.add(tile);
		onTheirWay.addAndGet(missing.size());
		var batch = new Batch(tile, missing.size(), listener);
		missing.forEach(pos -> world.get(pos, batch::add, batch::end));
	}
}
