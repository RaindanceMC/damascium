package de.raindancer118.damascium.horizon;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.world.level.ChunkPos;

/**
 * Has the world of the player make the land where nobody has been yet, from the player outwards. It is the same land that the player finds
 * there later on, since it is stored like any other.
 */
final class Explorer {
	private static final int CHUNKS = TileKey.SIDE / ChunkScan.SIDE;
	/** More at once would not be faster, but hold up the chunks around the player. */
	private static final int MOST_AT_ONCE = 32;
	/** A tick that takes longer leaves no time for this. */
	private static final long BUSY_NANOS = TimeUnit.MILLISECONDS.toNanos(35);
	/** After so many chunks it is time to look what is near now. */
	private static final int STEP = 8;

	private final RealChunks chunks;
	private final int tiles;
	private final AtomicInteger onTheirWay = new AtomicInteger();
	private Rings rings;
	private ChunkPos center;

	Explorer(RealChunks chunks, int reach) {
		this.chunks = chunks;
		tiles = reach / TileKey.SIDE;
	}

	/**
	 * Asks for the next chunks if there is time for them. Always on the same thread.
	 *
	 * @param listener gets every chunk, on another thread
	 * @return whether any are left
	 */
	boolean advance(ChunkPos player, Predicate<ChunkPos> isKnown, Consumer<ChunkBlocks> listener) {
		if (center == null || center.getChessboardDistance(player) > STEP) {
			center = player;
			rings = new Rings(Math.floorDiv(player.x, CHUNKS), Math.floorDiv(player.z, CHUNKS), tiles);
		}
		while (rings != null && onTheirWay.get() < MOST_AT_ONCE && chunks.level().getServer().getAverageTickTimeNanos() < BUSY_NANOS) {
			long tile = rings.next();
			if (tile == Rings.END) {
				rings = null;
			} else if (TileKey.distance(tile, player.getMiddleBlockX(), player.getMiddleBlockZ()) < tiles * TileKey.SIDE) {
				explore(tile, isKnown, listener);
			}
		}
		return rings != null || onTheirWay.get() > 0;
	}

	private void explore(long tile, Predicate<ChunkPos> isKnown, Consumer<ChunkBlocks> listener) {
		for (int i = 0; i < CHUNKS * CHUNKS; i++) {
			var pos = new ChunkPos(TileKey.x(tile) * CHUNKS + i % CHUNKS, TileKey.z(tile) * CHUNKS + i / CHUNKS);
			if (!isKnown.test(pos)) {
				onTheirWay.incrementAndGet();
				chunks.get(pos, listener, onTheirWay::decrementAndGet);
			}
		}
	}
}
