package de.raindancer118.damascium.horizon;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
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

		/** @return whether a tick takes so long that there is no time for this */
		boolean isBusy();

		/**
		 * Loads a chunk with its light, or makes it if nobody has been there.
		 *
		 * @param listener gets it on another thread, if nothing goes wrong
		 * @param end runs afterwards in any case
		 */
		void get(ChunkPos pos, Consumer<ChunkBlocks> listener, Runnable end);
	}

	enum Progress {
		/** There is more to look at right now. */
		GOES_ON,
		/** Chunks are on their way, or the world is busy. */
		WAITS, DONE
	}

	private static final int CHUNKS = TileKey.SIDE / ChunkScan.SIDE;
	/** More at once would not be faster, but hold up the chunks around the player. */
	private static final int MOST_AT_ONCE = 32;
	/** To know what is there, a tile has to be read from the disk. */
	private static final int MOST_LOOKED_AT = 16;
	/** After so many chunks it is time to look what is near now. */
	private static final int STEP = 8;

	private final Maker world;
	private final int tiles;
	private final AtomicInteger onTheirWay = new AtomicInteger();
	/** Tiles without any gap. */
	private final LongOpenHashSet complete = new LongOpenHashSet();
	private Rings rings;
	private ChunkPos center;

	Explorer(Maker world, int reach) {
		this.world = world;
		tiles = reach / TileKey.SIDE;
	}

	/**
	 * Asks for the next chunks if there is time for them. Always on the same thread.
	 *
	 * @param listener gets every chunk, on another thread
	 */
	Progress advance(ChunkPos player, Predicate<ChunkPos> isKnown, Consumer<ChunkBlocks> listener) {
		if (!world.isOpen()) {
			return Progress.DONE;
		}
		if (center == null || center.getChessboardDistance(player) > STEP) {
			center = player;
			rings = new Rings(Math.floorDiv(player.x, CHUNKS), Math.floorDiv(player.z, CHUNKS), tiles);
		}
		int lookedAt = 0;
		while (rings != null && onTheirWay.get() < MOST_AT_ONCE && !world.isBusy()) {
			if (lookedAt == MOST_LOOKED_AT) {
				return Progress.GOES_ON;
			}
			long tile = rings.next();
			if (tile == Rings.END) {
				rings = null;
			} else if (TileKey.distance(tile, player.getMiddleBlockX(), player.getMiddleBlockZ()) < tiles * TileKey.SIDE
					&& !complete.contains(tile)) {
				explore(tile, isKnown, listener);
				lookedAt++;
			}
		}
		return rings != null || onTheirWay.get() > 0 ? Progress.WAITS : Progress.DONE;
	}

	private void explore(long tile, Predicate<ChunkPos> isKnown, Consumer<ChunkBlocks> listener) {
		boolean isComplete = true;
		for (int i = 0; i < CHUNKS * CHUNKS; i++) {
			var pos = new ChunkPos(TileKey.x(tile) * CHUNKS + i % CHUNKS, TileKey.z(tile) * CHUNKS + i / CHUNKS);
			if (!isKnown.test(pos)) {
				isComplete = false;
				onTheirWay.incrementAndGet();
				world.get(pos, listener, onTheirWay::decrementAndGet);
			}
		}
		if (isComplete) {
			complete.add(tile);
		}
	}
}
